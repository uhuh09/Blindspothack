import SwiftUI
import WatchKit

@MainActor final class WristSession: ObservableObject {
    @Published private var playback = WristPlayback()
    var state: Snapshot { playback.state }
    var elapsed: Double { playback.elapsed }
    @Published private(set) var online = false
    @Published private(set) var local = false
    @Published private var pending: (id: UUID, request: Request)?
    @Published private(set) var alert = ""
    private let bridge = Bridge()
    private let runtime = WristRuntime()
    private var task: Task<Void,Never>?
    private var active = false
    private var checkingPulse = false
    var readyForCheck: Bool { !inSession && !busy && retryRevision == nil && alert.isEmpty }

    // Reuse the same mindfulness runtime through a transition to wrist taps.
    func beginQuietPeriod(interrupted: @escaping () -> Void) -> Bool {
        guard readyForCheck, active, !checkingPulse else { return false }
        checkingPulse = true
        runtime.interrupted = interrupted
        runtime.begin()
        return true
    }

    func endQuietPeriod() {
        guard checkingPulse else { return }
        checkingPulse = false
        runtime.interrupted = nil
        if !running { runtime.end() }
    }

    #if DEBUG && targetEnvironment(simulator)
    private(set) var demoTaps = false
    #endif

    func beginPulseTaps() {
        guard readyForCheck, checkingPulse, active else { return }
        #if DEBUG && targetEnvironment(simulator)
        demoTaps = true
        #endif
        solo()
    }

    var busy: Bool { pending != nil }
    var idleChoice: WristPlayback.StartChoice { playback.idleChoice(online: online) }
    var retryRevision: Double? { busy ? nil : playback.retryRevision }
    var idleTitle: String {
        if pending?.request == .stop { return "Ending…" }
        if pending?.request == .start { return "Starting…" }
        return idleChoice == .paired ? "Start both" : "Wrist only"
    }
    var running: Bool { state.state == .playing }
    var inSession: Bool { running || state.state == .paused }
    var step: Int { min(2,Int(elapsed / state.plan.third)) }
    var hint: String {
        if !running { return "Paused" }
        switch step {
        case 0: return state.wristTaps == true ? "Notice each tap" : "Look around"
        case 1: return state.plan.anchor == "color" ? "Find a color" : "Feel your " + state.plan.anchor
        default: return "Hear the room"
        }
    }

    init() {
        bridge.availability = { [weak self] ready in
            self?.online = ready
            if ready { self?.refresh() }
        }
        bridge.receive = { [weak self] state in self?.accept(state) }
        bridge.connect()
    }
    func focus(_ phase: ScenePhase) {
        active = phase == .active
        if active {
            if running { runtime.begin() }
            refresh()
        }
    }
    private func refresh() {
        guard !local else { return }
        bridge.ask(.read,revision:playback.lastRemote) { [weak self] snapshot in
            if let snapshot { self?.accept(snapshot) }
        }
    }
    private func accept(_ incoming: Snapshot) {
        guard !local, playback.accept(incoming, now:Date.now.timeIntervalSince1970) else { return }
        // A confirmed state change can arrive before the reply to End.
        if pending?.request == .stop { pending = nil }
        alert = ""
        updateTimer()
    }
    private func apply(_ incoming: Snapshot, resuming: Bool = false) {
        var next = incoming
        if local {
            next.revision = max(Date.now.timeIntervalSince1970, state.revision.nextUp)
            next.sessionRevision = state.sessionRevision ?? next.revision
        }
        next.wristTaps = local
        playback.load(next, now:Date.now.timeIntervalSince1970, resuming:resuming)
        updateTimer()
    }
    private func updateTimer() {
        task?.cancel()
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("watch-"+state.state.rawValue,state.origin,elapsed)
        #endif
        guard running else {
            if !checkingPulse { runtime.end() }
            return
        }
        if active { runtime.begin() }
        task = Task { [weak self] in
            while !Task.isCancelled {
                self?.tick()
                try? await Task.sleep(for:.milliseconds(40))
            }
        }
    }
    private func tick() {
        guard running else { return }
        let cue = playback.tick(now:Date.now.timeIntervalSince1970)
        guard elapsed < state.plan.length else { endHere(completed:true); return }
        if let cue {
            WKInterfaceDevice.current().play(.click)
            #if DEBUG && targetEnvironment(simulator)
            Trace.note("watch",cue.at,elapsed)
            #endif
        }
    }
    func start(_ choice: WristPlayback.StartChoice) {
        guard !inSession, !busy else { return }
        switch choice.resolve(online: online) {
        case .localTaps: solo()
        case .requestPhone: if idleChoice == .paired { command(.start) }
        case .unavailable: alert = "Check iPhone"
        }
    }
    func solo() {
        guard !inSession, !busy else { return }
        local = true
        alert = ""
        apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970+Snapshot.lead))
    }
    private func endHere(completed: Bool = false) {
        #if DEBUG && targetEnvironment(simulator)
        demoTaps = false
        #endif
        local = false
        apply(Snapshot(state:completed ? .finished : .idle))
        if playback.awaitingEnd { alert = "Check audio on iPhone" }
    }

    // The original phone revision stays frozen until idle confirmation or a new session.
    // Each retry needs another press and the bridge stamps a new, expiring message.
    func retryEnd(_ revision: Double) {
        guard !local, retryRevision == revision else { return }
        send(.stop, revision: revision)
    }

    func control(_ request: Request) -> () -> Void {
        let shown = state
        let wasLocal = local
        return {
            guard self.local == wasLocal, self.playback.permits(request, from: shown) else { return }
            self.command(request)
        }
    }

    func command(_ request: Request) {
        // A delayed wrist-only action must not become a phone command after End.
        guard state.permits(request), !busy || request == .stop else { return }
        if local {
            switch request {
            case .stop: endHere()
            case .pause: apply(Snapshot(state:.paused,offset:elapsed), resuming:true)
            case .resume: apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970,offset:elapsed), resuming:true)
            case .repeatStep,.next:
                let newStep = request == .next ? step+1 : step
                if newStep >= 3 { endHere(completed:true) }
                else { apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970+0.4,offset:Double(newStep)*state.plan.third)) }
            default: break
            }
            return
        }
        // Stop local taps immediately even if the phone acknowledgement is lost.
        if request == .stop {
            playback.endRemote()
            updateTimer()
        }
        send(request, revision: playback.lastRemote)
    }

    private func send(_ request: Request, revision: Double) {
        let token = UUID()
        alert = ""
        pending = (token, request)
        let done: (Snapshot?) -> Void = { [weak self] response in
            guard let self, self.pending?.id == token else { return }
            self.pending = nil
            if let response { self.accept(response) }
            if self.playback.awaitingEnd { self.alert = "Check audio on iPhone" }
            else if request != .stop && response == nil { self.alert = "Check iPhone" }
            else if request == .start && response?.state != .playing { self.alert = "Check iPhone sound" }
        }
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("request-"+request.rawValue)
        #endif
        bridge.ask(request, revision:revision,completion:done)
        Task {
            try? await Task.sleep(for:.seconds(8))
            done(nil)
        }
    }
}

private final class WristRuntime: NSObject, WKExtendedRuntimeSessionDelegate {
    private var session: WKExtendedRuntimeSession?
    var interrupted: (() -> Void)?
    func begin() {
        guard session == nil else { return }
        let current = WKExtendedRuntimeSession()
        session = current
        current.delegate = self
        current.start()
    }
    func end() {
        session?.invalidate()
        session = nil
    }
    func extendedRuntimeSessionDidStart(_ extendedRuntimeSession: WKExtendedRuntimeSession) {
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("runtime-start")
        #endif
    }
    func extendedRuntimeSessionWillExpire(_ extendedRuntimeSession: WKExtendedRuntimeSession) {}
    func extendedRuntimeSession(_ extendedRuntimeSession: WKExtendedRuntimeSession,
                                didInvalidateWith reason: WKExtendedRuntimeSessionInvalidationReason,
                                error: Error?) {
        if extendedRuntimeSession === session {
            session = nil
            interrupted?()
        }
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("runtime-end",Double(reason.rawValue),Double((error as NSError?)?.code ?? 0))
        #endif
    }
}
