import SwiftUI
import WatchKit

@MainActor final class WristSession: ObservableObject {
    @Published private(set) var state = Snapshot()
    @Published private(set) var elapsed = 0.0
    @Published private(set) var online = false
    @Published private(set) var local = false
    @Published private(set) var busy = false
    @Published private(set) var alert = ""
    private let bridge = Bridge()
    private let runtime = WristRuntime()
    private var lastRemote = 0.0
    private var cursor = CueCursor(CuePlan())
    private var task: Task<Void,Never>?
    private var pending = UUID()
    private var active = false
    var running: Bool { state.state == .playing }
    var inSession: Bool { running || state.state == .paused }
    var step: Int { min(2,Int(elapsed / state.plan.third)) }
    var hint: String {
        if !running { return "Paused" }
        switch step {
        case 0: return "Notice each tap"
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
        bridge.ask(.read,revision:lastRemote) { [weak self] snapshot in
            if let snapshot { self?.accept(snapshot) }
        }
    }
    private func accept(_ incoming: Snapshot) {
        guard !local, incoming.revision > lastRemote else { return }
        lastRemote = incoming.revision
        if incoming.state == .playing && incoming.position(now:Date.now.timeIntervalSince1970) >= incoming.plan.length {
            apply(Snapshot()); return
        }
        alert = ""
        apply(incoming)
    }
    private func apply(_ incoming: Snapshot) {
        task?.cancel()
        state = incoming
        elapsed = incoming.position(now:Date.now.timeIntervalSince1970)
        cursor = CueCursor(incoming.plan,from:incoming.offset)
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("watch-"+state.state.rawValue,state.origin,elapsed)
        #endif
        guard running else { runtime.end(); return }
        if active { runtime.begin() }
        task = Task { [weak self] in
            while !Task.isCancelled {
                self?.tick()
                try? await Task.sleep(for:.milliseconds(40))
            }
        }
    }
    private func tick() {
        elapsed = state.position(now:Date.now.timeIntervalSince1970)
        guard elapsed < state.plan.length else { endHere(completed:true); return }
        if let cue = cursor.take(at:elapsed) {
            WKInterfaceDevice.current().play(.click)
            #if DEBUG && targetEnvironment(simulator)
            Trace.note("watch",cue.at,elapsed)
            #endif
        }
    }
    func solo() {
        guard !inSession else { return }
        local = true
        alert = ""
        apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970+Snapshot.lead))
    }
    private func endHere(completed: Bool = false) {
        local = false
        apply(Snapshot(state:completed ? .finished : .idle))
    }
    func command(_ request: Request) {
        if local {
            switch request {
            case .stop: endHere()
            case .pause: apply(Snapshot(state:.paused,offset:elapsed))
            case .resume: apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970,offset:elapsed))
            case .repeatStep,.next:
                let newStep = request == .next ? step+1 : step
                if newStep >= 3 { endHere(completed:true) }
                else { apply(Snapshot(state:.playing,origin:Date.now.timeIntervalSince1970+0.4,offset:Double(newStep)*state.plan.third)) }
            default: break
            }
            return
        }
        // Stop local taps immediately even if the phone acknowledgement is lost.
        if request == .stop { endHere() }
        let token = UUID()
        alert = ""
        busy = true
        pending = token
        let done: (Snapshot?) -> Void = { [weak self] response in
            guard let self, self.pending == token else { return }
            self.pending = UUID()
            self.busy = false
            if let response {
                self.accept(response)
                if request == .start && response.state != .playing { self.alert = "Check iPhone sound" }
            } else {
                self.alert = request == .stop ? "Check audio on iPhone" : "Check iPhone"
            }
        }
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("request-"+request.rawValue)
        #endif
        bridge.ask(request, revision:lastRemote,completion:done)
        Task {
            try? await Task.sleep(for:.seconds(8))
            done(nil)
        }
    }
}

private final class WristRuntime: NSObject, WKExtendedRuntimeSessionDelegate {
    private var session: WKExtendedRuntimeSession?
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
        if extendedRuntimeSession === session { session = nil }
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("runtime-end",Double(reason.rawValue),Double((error as NSError?)?.code ?? 0))
        #endif
    }
}
