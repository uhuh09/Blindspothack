import WatchConnectivity

/// Context carries only the latest playback state. Transport controls use
/// interactive messages and expire, so a queued command can't restart a session.
final class Bridge: NSObject, WCSessionDelegate {
    var availability: ((Bool) -> Void)?
    var receive: ((Snapshot) -> Void)?
    var respond: ((Request, Double, Double) -> Snapshot)?
    private var link: WCSession?

    func connect() {
        guard WCSession.isSupported() else { return }
        link = .default
        link?.delegate = self
        link?.activate()
        // Recheck a first-install activation that has not yet completed.
        DispatchQueue.main.asyncAfter(deadline:.now()+4) { [weak self] in
            guard let link = self?.link, link.activationState != .activated else { return }
            link.activate()
        }
    }

    func send(_ state: Snapshot) {
        guard let link, link.activationState == .activated,
              let data = try? JSONEncoder().encode(state) else { return }
        #if os(iOS)
        guard link.isPaired, link.isWatchAppInstalled else { return }
        #endif
        let packet = ["score":data]
        try? link.updateApplicationContext(packet)
        if link.isReachable { link.sendMessage(packet, replyHandler:nil, errorHandler:{ _ in }) }
    }

    func ask(_ command: Request, revision: Double, completion: @escaping (Snapshot?) -> Void) {
        guard let link, link.activationState == .activated, link.isReachable else {
            completion(nil)
            return
        }
        let message: [String:Any] = ["request":command.rawValue, "time":Date.now.timeIntervalSince1970, "revision":revision]
        link.sendMessage(message, replyHandler: { reply in
            DispatchQueue.main.async { completion(Self.decode(reply)) }
        }, errorHandler: { _ in DispatchQueue.main.async { completion(nil) } })
    }

    private static func decode(_ message: [String:Any]) -> Snapshot? {
        guard let data = message["score"] as? Data else { return nil }
        return try? JSONDecoder().decode(Snapshot.self, from:data)
    }
    func session(_ session: WCSession, didReceiveMessage message: [String:Any],
                 replyHandler: @escaping ([String:Any]) -> Void) {
        DispatchQueue.main.async { [weak self] in
            guard let name = message["request"] as? String, let request = Request(rawValue:name),
                  let rev = message["revision"] as? Double, let sent = message["time"] as? Double,
                  let state = self?.respond?(request, rev, sent),
                  let data = try? JSONEncoder().encode(state) else { replyHandler([:]); return }
            replyHandler(["score":data])
        }
    }
    func session(_ session: WCSession, didReceiveMessage message: [String:Any]) {
        guard let state = Self.decode(message) else { return }
        DispatchQueue.main.async { [weak self] in self?.receive?(state) }
    }
    func session(_ session: WCSession, didReceiveApplicationContext applicationContext: [String:Any]) {
        self.session(session,didReceiveMessage:applicationContext)
    }
    func session(_ session: WCSession, activationDidCompleteWith state: WCSessionActivationState, error: Error?) {
        if state == .activated {
            self.session(session,didReceiveMessage:session.receivedApplicationContext)
        }
        sessionReachabilityDidChange(session)
    }
    func sessionReachabilityDidChange(_ session: WCSession) {
        DispatchQueue.main.async { [weak self] in
            let active = session.activationState == .activated
            #if os(iOS)
            self?.availability?(active && session.isPaired && session.isWatchAppInstalled && session.isReachable)
            #else
            self?.availability?(active && session.isReachable)
            #endif
        }
    }
    #if os(iOS)
    func sessionDidBecomeInactive(_ session: WCSession) {
        DispatchQueue.main.async { [weak self] in self?.availability?(false) }
    }
    func sessionDidDeactivate(_ session: WCSession) { session.activate() }
    func sessionWatchStateDidChange(_ session: WCSession) { sessionReachabilityDidChange(session) }
    #endif
}
