import AVFAudio
import Foundation

/// No microphone or live speech synthesis. Do not infer that a Bluetooth output
/// is headphones. Spoken prompts require confirming this specific route.
@MainActor final class Sound {
    private let session = AVAudioSession.sharedInstance()
    private var chimes: Chimes?
    private var track: AVAudioPlayer?
    private var cached: (CuePlan, Data)?
    var playhead: Double? { track?.currentTime }
    private var speech: AVAudioPlayer?
    // A display name can belong to two different headsets. A reconnect also needs a new tap.
    struct VoiceRoute: Equatable {
        let uid: String
        let revision: UInt
    }
    struct VoiceConsent {
        private var revision: UInt = 0
        private var approved: VoiceRoute?

        func route(_ uid: String) -> VoiceRoute { VoiceRoute(uid: uid, revision: revision) }
        mutating func confirm(_ shown: VoiceRoute, current: VoiceRoute?) {
            approved = shown == current && shown.revision == revision ? shown : nil
        }
        func allows(_ current: VoiceRoute?) -> Bool { approved != nil && approved == current }
        mutating func revoke() {
            revision &+= 1
            approved = nil
        }
    }
    private var consent = VoiceConsent()
    private(set) var activeOutput: String?
    var level: Float = 0.4 { didSet { track?.volume = level; speech?.volume = level; chimes?.level = level } }

    static func allowed(_ routes: [AVAudioSession.Port]) -> Bool {
        guard routes.count == 1, let only = routes.first else { return false }
        return [.headphones, .bluetoothA2DP, .bluetoothLE, .bluetoothHFP].contains(only)
    }
    private var outputs: [AVAudioSessionPortDescription] { session.currentRoute.outputs }
    var eligible: Bool { Self.allowed(outputs.map(\.portType)) }
    var output: String { outputs.first?.portName ?? "No output" }
    private let readOutputID: (() -> String)?
    init(readOutputID: (() -> String)? = nil) {
        self.readOutputID = readOutputID
    }
    var routeID: String { readOutputID?() ?? outputs.map(\.uid).joined(separator: "|") }
    var voiceRoute: VoiceRoute? {
        let current = outputs
        guard Self.allowed(current.map(\.portType)), let id = current.first?.uid, !id.isEmpty else { return nil }
        return consent.route(id)
    }
    var canSpeak: Bool { consent.allows(voiceRoute) }
    func confirm(_ shown: VoiceRoute) {
        let current = voiceRoute
        consent.confirm(shown, current: current)
    }
    func revoke() {
        consent.revoke()
        speech?.stop()
        speech = nil
    }

    func prepare() throws {
        try session.setCategory(.playback, mode: .default, options: [])
        try session.setPrefersInterruptionOnRouteDisconnect(true)
        try session.setActive(true)
        if chimes == nil { chimes = Chimes() }
        guard let chimes else { return }
        chimes.level = level
        activeOutput = routeID
    }
    func schedule(_ plan: CuePlan, from offset: Double, lead: Double) throws -> Double {
        guard let chimes else { throw PlaybackIssue.unavailable }
        if cached?.0 != plan { cached = (plan, try chimes.render(plan)) }
        guard let data = cached?.1 else { throw PlaybackIssue.unavailable }
        #if DEBUG && targetEnvironment(simulator)
        if Trace.pairedRun { try? data.write(to:URL.documentsDirectory.appending(path:"cove-rehearsal.wav")) }
        #endif
        let player = try AVAudioPlayer(data:data,fileTypeHint:"com.microsoft.waveform-audio")
        player.volume = level
        player.currentTime = offset
        guard player.prepareToPlay(), activeOutput == routeID, !plan.spoken || canSpeak else {
            throw PlaybackIssue.unavailable
        }
        let target = player.deviceCurrentTime + lead
        let origin = Date.now.timeIntervalSince1970 + lead
        guard player.play(atTime:target) else { throw PlaybackIssue.unavailable }
        track = player
        return origin
    }
    private enum PlaybackIssue: Error { case unavailable }

    func ring(_ hz: Int, side: Int = 0, gain: Float = 1) {
        chimes?.play(hz, side: side, level: gain)
    }
    @discardableResult
    func say(_ file: String) -> Bool {
        guard canSpeak, let url = Bundle.main.url(forResource: file, withExtension: "mp3"),
              let player = try? AVAudioPlayer(contentsOf: url) else { return false }
        speech?.stop()
        player.volume = level
        speech = player
        guard canSpeak else { return false }
        return player.play()
    }
    func clear() { track?.stop(); track = nil; speech?.stop(); speech = nil; chimes?.clear() }
    func close() {
        let used = chimes != nil
        activeOutput = nil
        clear()
        chimes = nil; cached = nil
        if used { try? session.setActive(false, options: .notifyOthersOnDeactivation) }
    }
}
