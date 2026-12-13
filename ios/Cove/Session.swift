import SwiftUI
import AVFAudio
import Combine

enum OutputMode: String, CaseIterable, Codable {
    case spatial = "Spatial", centered = "Centered", taps = "Taps", silent = "Silent"
    var muted: Bool { self == .silent || self == .taps }
    var detail: String {
        switch self {
        case .spatial: "Chimes come from the left, right and center."
        case .centered: "Each chime stays in front of you."
        case .taps: "Feel each cue as a soft tap with no sound. Keep Cove open."
        case .silent: "Read one prompt at a time without sound."
        }
    }
}
enum Anchor: String, CaseIterable, Codable {
    case hands, feet, color
    var title: String {
        switch self {
        case .hands: "Notice your hands."
        case .feet: "Notice your feet."
        case .color: "Find a color."
        }
    }
    var cue: String {
        switch self {
        case .hands: "Feel what your hands are touching. Notice the texture."
        case .feet: "Notice the surface supporting your feet."
        case .color: "Find a color nearby. Notice where it gets lighter or darker."
        }
    }
}
struct Preferences: Codable {
    var duration = 90
    var mode = OutputMode.spatial
    var anchor = Anchor.hands
    var volume: Float = 0.38
    var ripples = true
    static var saved: Self {
        guard let data = UserDefaults.standard.data(forKey: "cove.options"),
              let p = try? JSONDecoder().decode(Self.self, from: data),
              [30,90,180].contains(p.duration), (0...1).contains(p.volume) else { return .init() }
        return p
    }
}
enum Phase { case home, playing, paused, complete }
enum Sheet: String, Identifiable { case settings, about, duration, sound, voice, access, support
    var id: String { rawValue }
}

@MainActor final class Session: ObservableObject {
    static let shared = Session()
    @Published var options: Preferences = .saved {
        didSet {
            if options.mode.muted { voice = false; sound.revoke() }
            sound.level = options.volume
            if persist, let data = try? JSONEncoder().encode(options) { UserDefaults.standard.set(data, forKey: "cove.options") }
        }
    }
    @Published var sheet: Sheet?
    @Published private(set) var phase = Phase.home
    @Published private(set) var step = 0
    @Published private(set) var elapsed: TimeInterval = 0
    @Published private(set) var voice = false
    @Published private(set) var quiet = false
    @Published private(set) var message = ""
    @Published private(set) var testLabel = ""
    @Published var feedback: String?
    @Published private(set) var pulse = 0
    @Published private(set) var direction = 0
    @Published private(set) var routeLabel: String
    let sound = Sound()
    private var ticker: Task<Void, Never>?
    private var preview: Task<Void, Never>?
    @Published private(set) var watchReady = false
    @Published var phoneTaps = UserDefaults.standard.bool(forKey:"cove.phoneTaps") {
        didSet { if persist { UserDefaults.standard.set(phoneTaps, forKey:"cove.phoneTaps") } }
    }
    private var foreground = false
    private var prompts: [(Double,String)] = []
    private var cursor = CueCursor(CuePlan())
    private var base = 0.0
    private var snapshot = Snapshot()
    private let bridge = Bridge()
    private let media = MediaControls()
    private var observations: Set<AnyCancellable> = []
    var active: Bool { phase == .playing || phase == .paused }
    var silent: Bool { quiet || options.mode.muted }
    var stepLength: Double { Double(options.duration)/3 }
    var position: Double { min(Double(options.duration), Double(step)*stepLength+elapsed) }
    var fraction: Double { position/Double(options.duration) }
    var remaining: String {
        let s = Int(ceil(Double(options.duration) - position))
        return String(format: "%d:%02d", s/60, s%60)
    }
    private let persist: Bool
    init(persist: Bool = true) {
        self.persist = persist
        routeLabel = sound.output
        if !persist { options = Preferences() }
        #if DEBUG && targetEnvironment(simulator)
        if persist && Trace.pairedRun {
            options = Preferences(duration:30)
        }
        #endif
        sound.level = options.volume
        guard persist else { return }
        snapshot.revision = Date.now.timeIntervalSince1970
        bridge.respond = { [weak self] in self?.handle($0,revision:$1,sent:$2) ?? Snapshot() }
        bridge.availability = { [weak self] ready in
            guard let self else { return }
            self.watchReady = ready
            self.bridge.send(self.snapshot)
        }
        bridge.connect()
        media.bind { [weak self] action in
            guard let self else { return }
            _ = self.handle(action,revision:self.snapshot.revision,sent:Date.now.timeIntervalSince1970)
        }
        observeAudio()
    }

    private func observeAudio() {
        let nc = NotificationCenter.default
        nc.publisher(for:AVAudioSession.interruptionNotification).receive(on:RunLoop.main).sink { [weak self] event in
            if event.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt == AVAudioSession.InterruptionType.began.rawValue {
                self?.interrupt()
            }
        }.store(in:&observations)
        nc.publisher(for:AVAudioSession.mediaServicesWereResetNotification).receive(on:RunLoop.main)
            .sink { [weak self] _ in self?.outputChanged() }.store(in:&observations)
        nc.publisher(for:AVAudioSession.routeChangeNotification).receive(on:RunLoop.main)
            .sink { [weak self] event in
                guard let self else { return }
                let raw = event.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt ?? 0
                let old = event.userInfo?[AVAudioSessionRouteChangePreviousRouteKey] as? AVAudioSessionRouteDescription
                let oldID = old?.outputs.map(\.uid).joined(separator:"|")
                if raw == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue ||
                    (oldID != nil && oldID != self.sound.routeID) || (self.voice && !self.sound.canSpeak) {
                    self.outputChanged()
                }
            }.store(in:&observations)
    }
    var instruction: (String,String) {
        switch phase {
        case .home:
            return ("Take a moment.", options.mode == .taps ? "Follow gentle taps back to your surroundings." : options.mode.muted ? "Three quiet prompts to notice the world around you." : "Follow gentle sounds back to your surroundings.")
        case .paused: return ("Paused.", message.isEmpty ? "Continue when you want, or end the session here." : message)
        case .complete:
            switch feedback {
            case "Helpful": return ("Take your time.", "You can come back to these cues whenever you like.")
            case "No change": return ("That’s okay.", "There’s no result you need to reach.")
            case "Uncomfortable": return ("We’ll stop here.", "Sound is off. If you feel unsettled, consider reaching out to someone you trust.")
            default: return ("Session complete.", "How did this exercise feel for you?")
            }
        case .playing:
            if step == 0 {
                if options.mode == .taps { return ("Notice each tap.", "Feel the rhythm in your hand. There’s nothing to match.") }
                if silent { return ("Look around.", "Find an object nearby. Trace its outline with your eyes.") }
                return ("Follow the chime.",options.mode == .spatial ? "Notice where each chime seems to come from." : "Notice the sound as it rises and fades.")
            }
            if step == 1 { return (options.anchor.title,options.anchor.cue) }
            return ("Listen to the room.", silent ? "Notice one sound around you, or a moment of quiet." : "As the chimes fade, listen for one sound in the room.")
        }
    }

    func toggle() {
        switch phase {
        case .home, .complete: start()
        case .playing: pause()
        case .paused: play(step, resume: true)
        }
    }
    func start() {
        guard !active else { return }
        cancelPreview()
        sheet = nil; quiet = false; feedback = nil
        play(0)
    }
    func play(_ next: Int, resume: Bool = false) {
        ticker?.cancel()
        sound.clear()
        guard next < 3 else { finish(); return }
        step = next
        message = ""
        if !resume { elapsed = 0 }
        phase = .playing
        let plan = CuePlan(duration:options.duration, spatial:options.mode == .spatial,
                           spoken:voice && !silent, anchor:options.anchor.rawValue)
        let offset = position
        var origin = Date.now.timeIntervalSince1970
        if !silent {
            do {
                try sound.prepare()
                if voice && !sound.canSpeak { outputChanged(); return }
                let wait = Snapshot.leadTime(paired:watchReady,background:!foreground)
                origin = try sound.schedule(plan,from:offset,lead:wait)
            } catch { pause("Sound is unavailable. Try again or choose silence."); return }
        }
        // Use a shared epoch for transfer, then monotonic time on the phone.
        base = ProcessInfo.processInfo.systemUptime + (origin - Date.now.timeIntervalSince1970)
        cursor = CueCursor(plan,from:offset)
        prompts = [(0.0,"chime"), (stepLength,plan.anchor), (2*stepLength,"room"), (plan.length-2.65,"finish")]
            .filter { $0.0 >= offset }
        if persist { UIApplication.shared.isIdleTimerDisabled = silent && foreground }
        publish(.playing, plan:plan, origin:origin)
        ticker = Task { [weak self] in
            while !Task.isCancelled {
                self?.advance()
                try? await Task.sleep(for:.milliseconds(40))
            }
        }
    }

    private func advance() {
        guard phase == .playing else { return }
        let delta = ProcessInfo.processInfo.systemUptime - base
        guard delta >= 0 else { return }
        let time = snapshot.offset + delta
        guard time < Double(options.duration) else { finish(); return }
        step = min(Int(time / stepLength),2)
        elapsed = time - Double(step)*stepLength
        if voice && !silent {
            if !sound.canSpeak { outputChanged(); return }
            while let prompt = prompts.first, prompt.0 <= time {
                prompts.removeFirst()
                if time - prompt.0 < 0.5 { sound.say(prompt.1) }
            }
        }
        guard let cue = cursor.take(at:time) else { return }
        if !silent { direction = cue.side; pulse += 1 }
        if foreground && (options.mode == .taps || (phoneTaps && !silent)) { UIImpactFeedbackGenerator(style:.soft).impactOccurred(intensity:0.55) }
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("phone",cue.at,sound.playhead ?? time)
        #endif
    }

    func pause(_ info: String = "") {
        guard phase == .playing else { return }
        phase = .paused; message = info
        halt()
        publish(.paused)
    }
    func finish() {
        phase = .complete; feedback = nil
        halt()
        publish(.finished)
    }
    func home() {
        halt()
        phase = .home; step = 0; elapsed = 0; quiet = false; feedback = nil; message = ""
        publish(.idle)
    }
    func silence() {
        quiet = true; voice = false; sound.revoke(); sound.close()
        play(step)
    }
    private func halt() {
        ticker?.cancel(); ticker = nil
        sound.close()
        if persist { UIApplication.shared.isIdleTimerDisabled = false }
    }

    func sceneChanged(_ value: ScenePhase) {
        #if DEBUG && targetEnvironment(simulator)
        if persist { Trace.note("scene-"+String(describing:value),position,sound.playhead ?? 0) }
        #endif
        foreground = value == .active
        if !foreground { cancelPreview() }
        if value == .background, silent { pause("Open Cove to continue the text prompts.") }
        if foreground { advance() }
    }

    private func publish(_ state: Playback, plan: CuePlan? = nil, origin: Double = 0) {
        let now = Date.now.timeIntervalSince1970
        snapshot = Snapshot(state:state, plan:plan ?? snapshot.plan, origin:origin,
                            offset:position, revision:max(now,snapshot.revision+0.000001))
        guard persist else { return }
        bridge.send(snapshot)
        media.update(active:active && !silent, playing:phase == .playing,
                     duration:Double(options.duration),position:position)
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("phone-" + state.rawValue,origin,position)
        #endif
    }

    func handle(_ command: Request, revision: Double, sent: Double) -> Snapshot {
        #if DEBUG && targetEnvironment(simulator)
        if persist && command != .read { Trace.note("received-" + command.rawValue,foreground ? 1 : 0) }
        #endif
        guard snapshot.accepts(command, revision:revision,sent:sent,now:Date.now.timeIntervalSince1970) else { return snapshot }
        switch command {
        case .read: break
        case .start:
            // An off-screen silent session would have no local output.
            if !options.mode.muted || foreground { watchReady = true; start() }
        case .resume: if !silent || foreground { toggle() }
        case .pause: pause()
        case .next: play(step+1)
        case .repeatStep: play(step)
        case .stop: home()
        }
        return snapshot
    }

    func present(_ choice: Sheet) {
        pause()
        routeLabel = sound.output
        sheet = choice
    }
    func toggleGuide() {
        if voice { sound.revoke(); voice = false }
        else { present(.voice) }
    }
    func enableVoice() {
        guard routeLabel == sound.output else { routeLabel = sound.output; return }
        sound.confirm(); voice = sound.canSpeak
        if voice { sheet = nil }
    }
    func outputChanged() {
        routeLabel = sound.output
        sound.revoke(); voice = false
        if !silent { pause("Audio output changed. Check your headphones before continuing.") }
        cancelPreview()
    }
    func interrupt() {
        pause("Playback paused. Continue when you’re ready.")
        cancelPreview()
    }
    func cancelPreview() {
        preview?.cancel(); preview = nil; testLabel = ""
        if phase != .playing { sound.close() }
    }
    func testSound() {
        if !testLabel.isEmpty { cancelPreview(); return }
        guard !silent, phase != .playing else { return }
        do { try sound.prepare() } catch { testLabel = "Unavailable · Dismiss";return }
        preview = Task { [weak self] in
            guard let self else { return }
            if self.voice && self.sound.say("test") {
                self.testLabel = "Voice"; try? await Task.sleep(for:.seconds(2))
            }
            for i in 0..<3 {
                if Task.isCancelled { return }
                let spatial = self.options.mode == .spatial
                self.testLabel = spatial ? ["Left","Right","Center"][i] : "Center"
                self.sound.ring([330,392,294][i],side:spatial ? [-1,1,0][i] : 0)
                try? await Task.sleep(for:.milliseconds(1700))
            }
            if !Task.isCancelled { self.cancelPreview() }
        }
    }
}
