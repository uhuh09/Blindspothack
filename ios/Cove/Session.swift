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
        case .silent: "Read the prompts in Menu without sound."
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
        case .hands: "Notice one texture under your fingers."
        case .feet: "Notice the surface supporting your feet."
        case .color: "See if you can find one color nearby."
        }
    }
}
struct Preferences: Codable {
    var duration = 90
    var mode = OutputMode.spatial
    var anchor = Anchor.hands
    var volume: Float = 0.38
    var ripples = true

    private static let key = "cove.options"

    static func loadPhoneTaps(from defaults: UserDefaults = .standard) -> Bool {
        // UserDefaults.bool also accepts numbers and strings such as "YES".
        guard let stored = defaults.object(forKey: "cove.phoneTaps") as? NSNumber,
              CFGetTypeID(stored) == CFBooleanGetTypeID() else { return false }
        return stored.boolValue
    }

    static func load(from defaults: UserDefaults = .standard) -> Self {
        // Only a fresh install defaults to chimes. A damaged record may have been Silent.
        guard let record = defaults.object(forKey: key) else { return .init() }
        guard let data = record as? Data,
              let saved = try? JSONDecoder().decode(Self.self, from: data),
              [30, 90, 180].contains(saved.duration), (0.01...1).contains(saved.volume)
        else { return .init(mode: .silent) }
        return saved
    }

    func save(to defaults: UserDefaults = .standard) {
        if let data = try? JSONEncoder().encode(self) { defaults.set(data, forKey: Self.key) }
    }
}
enum Phase { case home, playing, paused, complete }
enum Sheet: String, Identifiable { case menu, settings, about, duration, sound, voice, access, support, checkIn
    var id: String { rawValue }
}

@MainActor final class Session: ObservableObject {
    static let shared = Session()
    @Published var options: Preferences {
        didSet {
            if options.mode.muted {
                voice = false
                sound.revoke()
                cancelPreview()
            }
            sound.level = options.volume
            if persist { options.save() }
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
    @Published private(set) var feedback: String?
    var outcomeRevision: Double? { phase == .complete ? snapshot.revision : nil }

    func reflect(_ answer: String, for revision: Double) {
        guard outcomeRevision == revision, feedback == nil else { return }
        feedback = answer
    }
    @Published private(set) var pulse = 0
    @Published private(set) var direction = 0
    @Published private(set) var routeLabel: String
    let sound: Sound
    // Keep only the current exercise's route in memory, even when Pause closes the player.
    private var exerciseOutput: String?
    private var reviewOutput: String?
    private var ticker: Task<Void, Never>?
    private var preview: Task<Void, Never>?
    @Published private(set) var watchReady = false
    @Published var phoneTaps: Bool {
        didSet { if persist { UserDefaults.standard.set(phoneTaps, forKey:"cove.phoneTaps") } }
    }
    private var foreground = false
    private var cursor = CueCursor(CuePlan())
    private var base = 0.0
    private var snapshot = Snapshot()
    private var activeRevisions: Set<Double> = []
    private var hasPublished = false
    private let bridge = Bridge()
    private let media = MediaControls()
    private var observations: Set<AnyCancellable> = []
    var active: Bool { phase == .playing || phase == .paused }
    @Published private var beforePhoneCheck: Snapshot?
    var checkInTaps: Bool { beforePhoneCheck != nil }
    private var duration: Int { checkInTaps ? 30 : options.duration }
    private var mode: OutputMode { checkInTaps ? .taps : options.mode }
    var silent: Bool { quiet || mode.muted }
    var automaticCue: String? {
        phase == .playing && !silent && !voice ? instruction.1 : nil
    }
    var primaryValue: String {
        if active && !silent { return instruction.1 }
        let mode = quiet ? OutputMode.silent : self.mode
        return "\(mode.rawValue), \(duration) seconds"
    }
    var stepLength: Double { Double(duration)/3 }
    var position: Double { min(Double(duration), Double(step)*stepLength+elapsed) }
    var fraction: Double { position/Double(duration) }
    var remaining: String {
        let s = Int(ceil(Double(duration) - position))
        return String(format: "%d:%02d", s/60, s%60)
    }
    private let persist: Bool
    private let uptime: () -> TimeInterval
    init(persist: Bool = true, sound audio: Sound? = nil, uptime: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime }) {
        self.sound = audio ?? Sound()
        self.uptime = uptime
        self.persist = persist
        options = persist ? Preferences.load() : Preferences()
        phoneTaps = persist && Preferences.loadPhoneTaps()
        routeLabel = sound.output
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
            if !self.checkInTaps { self.bridge.send(self.snapshot) }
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
            return ("Take a moment.", mode == .taps ? "Follow gentle taps back to your surroundings." : options.mode.muted ? "Three quiet prompts to notice the world around you." : "Follow gentle sounds back to your surroundings.")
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
                if mode == .taps { return ("Notice each tap.", "Feel the rhythm in your hand. There’s nothing to match.") }
                if silent { return ("Look around.", "Find an object nearby. Trace its outline with your eyes.") }
                return ("Follow the chime.", "If you like, notice one chime as it fades.")
            }
            if step == 1 { return (options.anchor.title,options.anchor.cue) }
            return ("Listen to the room.", "Notice a sound around you, or a moment of quiet.")
        }
    }

    enum PrimaryAction: String {
        case start = "Start session"
        case stop = "Stop session"
        case resume = "Resume session"
        case review = "Check audio output"
    }

    var primaryAction: PrimaryAction {
        switch phase {
        case .home, .complete: .start
        case .playing: .stop
        case .paused: !silent && !message.isEmpty ? .review : .resume
        }
    }

    func landingAction(for action: PrimaryAction) -> () -> Void {
        if action == .stop { return panelStop(dismiss: {}) ?? {} }
        // Play or Resume belongs only to the state that offered it.
        let revision = snapshot.revision
        return {
            guard self.snapshot.revision == revision, self.primaryAction == action else { return }
            self.performPrimaryAction()
        }
    }

    enum StepAction { case repeatStep, next, silence }

    func panelStep(_ action: StepAction) -> () -> Void {
        let revision = snapshot.revision
        let shown = step
        return {
            guard self.active, self.snapshot.revision == revision, self.step == shown else { return }
            switch action {
            case .repeatStep: self.play(shown)
            case .next: self.play(shown + 1)
            case .silence: self.silence()
            }
        }
    }

    func panelToggle() -> () -> Void {
        let revision = snapshot.revision
        let reviewed = primaryAction == .review ? reviewOutput : nil
        return {
            guard self.active, self.snapshot.revision == revision else { return }
            if let reviewed {
                self.beginStep(self.step, resume: true, reviewedOutput: reviewed)
            } else {
                self.toggle()
            }
        }
    }

    func panelStop(dismiss: @escaping () -> Void) -> (() -> Void)? {
        // Pause, output review and Resume publish new snapshots for the same exercise.
        guard active, let exercise = snapshot.sessionRevision else { return nil }
        return {
            guard self.active, self.snapshot.sessionRevision == exercise else { return }
            self.home()
            if self.phase == .home { dismiss() }
        }
    }

    func performPrimaryAction() {
        switch primaryAction {
        case .start: start()
        case .stop: home()
        case .resume: toggle()
        case .review: present(.menu)
        }
    }

    /// A deliberate Play request can start audio or resume a normal pause. It cannot
    /// open a sheet, undo silence, or acknowledge an interruption on someone's behalf.
    func playAudioFromControl() {
        guard !silent, primaryAction == .start || primaryAction == .resume else { return }
        // This control is available to anyone holding the phone. Start with sound only.
        if voice { toggleGuide() }
        performPrimaryAction()
    }

    func toggle() {
        switch phase {
        case .home, .complete: start()
        case .playing: pause()
        case .paused: play(step, resume: true)
        }
    }
    // Bind the offer to its original idle state. It must never become a later Start.
    func tapOffer() -> () -> Void {
        let revision = snapshot.revision
        return { [weak self] in
            guard let self, self.foreground, !self.active, self.snapshot.revision == revision else { return }
            self.voice = false
            self.sound.revoke()
            self.beforePhoneCheck = self.snapshot
            self.start()
        }
    }

    func start() {
        guard !active else { return }
        sheet = nil; quiet = false; feedback = nil
        beginStep(0)
    }
    func play(_ next: Int, resume: Bool = false) {
        // A queued Next or Repeat belongs to a live session, never a new one.
        guard active else { return }
        beginStep(next, resume: resume)
    }
    private func beginStep(_ next: Int, resume: Bool = false, reviewedOutput: String? = nil) {
        let revision = snapshot.revision
        let expected = reviewedOutput ?? exerciseOutput
        // Route notifications can arrive after the next button, shortcut or Watch request.
        if !silent, next < 3, let expected, expected.isEmpty || sound.routeID != expected {
            outputChanged()
            return
        }
        cancelPreview()
        ticker?.cancel()
        sound.clear()
        guard next < 3 else { finish(); return }
        step = next
        message = ""
        if !resume { elapsed = 0 }
        // A synchronous observer can end the exercise while the step changes.
        guard snapshot.revision == revision else { return }
        phase = .playing
        let plan = CuePlan(duration:duration, spatial:mode == .spatial,
                           spoken:voice && !silent, anchor:options.anchor.rawValue)
        let offset = position
        cursor = CueCursor(plan, from: offset, resuming: resume ? cursor : nil)
        var origin = Date.now.timeIntervalSince1970
        if !silent {
            do {
                try sound.prepare()
                // Activation can itself change the route. Sound.schedule checks once more
                // immediately before asking the player to start.
                guard let prepared = sound.activeOutput, !prepared.isEmpty,
                      expected == nil || prepared == expected else { outputChanged(); return }
                if voice && !sound.canSpeak { outputChanged(); return }
                let wait = Snapshot.leadTime(paired:watchReady,background:!foreground)
                origin = try sound.schedule(plan,from:offset,lead:wait)
                exerciseOutput = prepared
                reviewOutput = nil
            } catch { pause("Sound is unavailable. Try again or choose silence."); return }
        }
        // Use a shared epoch for transfer, then monotonic time on the phone.
        base = uptime() + (origin - Date.now.timeIntervalSince1970)
        if persist { UIApplication.shared.isIdleTimerDisabled = silent && foreground }
        publish(.playing, plan:plan, origin:origin, resuming:resume)
        ticker = Task { [weak self] in
            while !Task.isCancelled {
                self?.advance()
                try? await Task.sleep(for:.milliseconds(40))
            }
        }
    }

    private func advance() {
        guard phase == .playing else { return }
        let delta = uptime() - base
        guard delta >= 0 else { return }
        let time = snapshot.offset + delta
        guard time < Double(duration) else { finish(); return }
        let revision = snapshot.revision
        step = min(Int(time / stepLength),2)
        elapsed = time - Double(step)*stepLength
        guard snapshot.revision == revision else { return }
        if voice && !silent {
            if !sound.canSpeak { outputChanged(); return }
            if let prompt = cursor.takePrompt(at: time), !sound.say(prompt) {
                sound.revoke()
                voice = false
                pause("Voice is unavailable. Check your headphones or choose silence.")
                return
            }
        }
        guard let cue = cursor.take(at:time) else { return }
        if !silent { direction = cue.side; pulse += 1 }
        if foreground && (mode == .taps || (phoneTaps && !silent)) { UIImpactFeedbackGenerator(style:.soft).impactOccurred(intensity:0.55) }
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
        exerciseOutput = nil
        reviewOutput = nil
        phase = .complete; feedback = nil; quiet = false
        halt()
        publish(.finished)
    }
    func home() {
        exerciseOutput = nil
        reviewOutput = nil
        halt()
        phase = .home; step = 0; elapsed = 0; quiet = false; feedback = nil; message = ""
        publish(.idle)
    }
    func silence() {
        guard active, !silent else { return }
        exerciseOutput = nil
        reviewOutput = nil
        quiet = true; voice = false; sound.revoke(); sound.close()
        play(step, resume: true)
    }
    private func halt() {
        ticker?.cancel(); ticker = nil
        stopPreviewTask()
        sound.close()
        if persist { UIApplication.shared.isIdleTimerDisabled = false }
    }

    func sceneChanged(_ value: ScenePhase) {
        #if DEBUG && targetEnvironment(simulator)
        if persist { Trace.note("scene-"+String(describing:value),position,sound.playhead ?? 0) }
        #endif
        foreground = value == .active
        if !foreground { cancelPreview() }
        if value == .background {
            sheet = nil
            if silent { pause("Open Cove to continue the text prompts.") }
        }
        if foreground { advance() }
    }

    private func publish(_ state: Playback, plan: CuePlan? = nil, origin: Double = 0, resuming: Bool = false) {
        let revision = max(Date.now.timeIntervalSince1970, snapshot.revision + 0.000001)
        hasPublished = true
        var next = Snapshot(state:state, plan:plan ?? snapshot.plan, origin:origin,
                            offset:position, revision:revision)
        if active {
            activeRevisions.insert(revision)
            next.sessionRevision = snapshot.sessionRevision ?? revision
            // Pause and Resume keep the same delivery history even if the Watch missed Pause.
            next.cueRevision = state == .playing && !resuming ? revision : snapshot.cueRevision ?? revision
            next.wristTaps = !silent || mode == .taps
        } else {
            activeRevisions.removeAll()
        }
        // The Watch sees only the last public state during a phone-only check.
        // Return to a neutral idle snapshot without sending the temporary score.
        if let previous = beforePhoneCheck, !active {
            next = Snapshot(state: .idle, plan: previous.plan, revision: revision)
            beforePhoneCheck = nil
        }
        snapshot = next
        guard persist, !checkInTaps else { return }
        bridge.send(snapshot)
        media.update(active:active && !silent, playing:phase == .playing, canResume:primaryAction == .resume,
                     duration:Double(duration),position:position)
        #if DEBUG && targetEnvironment(simulator)
        Trace.note("phone-" + state.rawValue,origin,position)
        #endif
    }

    func handle(_ command: Request, revision: Double, sent: Double) -> Snapshot {
        #if DEBUG && targetEnvironment(simulator)
        if persist && command != .read { Trace.note("received-" + command.rawValue,foreground ? 1 : 0) }
        #endif
        if let beforePhoneCheck { return beforePhoneCheck }
        guard snapshot.accepts(command, revision:revision, sent:sent, now:Date.now.timeIntervalSince1970,
                               activeRevisions:activeRevisions) else { return snapshot }
        let canContinue = (!silent || foreground) && primaryAction != .review
        switch command {
        case .read: break
        case .start:
            // A Watch can wake a cold phone before its first state sync. Once a session
            // has run, an older Start must never undo Stop or completion.
            guard !hasPublished || revision == snapshot.revision else { break }
            // An off-screen silent session would have no local output.
            if !options.mode.muted || foreground { watchReady = true; start() }
        case .resume: if canContinue { toggle() }
        case .pause: pause()
        case .next: if canContinue { play(step+1) }
        case .repeatStep: if canContinue { play(step) }
        case .stop: home()
        }
        return snapshot
    }

    func present(_ choice: Sheet) {
        // The menu doubles as a live cue reader. Entering a separate panel pauses playback.
        if choice != .menu { pause() }
        routeLabel = sound.output
        sheet = choice
    }
    func toggleGuide() {
        if voice { sound.revoke(); voice = false }
        else { present(.voice) }
    }
    func enableVoice(for shown: Sound.VoiceRoute) {
        guard !active, !options.mode.muted else { return }
        guard routeLabel == sound.output else { routeLabel = sound.output; return }
        sound.confirm(shown)
        voice = sound.canSpeak
        if voice { sheet = nil }
    }
    func outputChanged() {
        routeLabel = sound.output
        sound.revoke(); voice = false
        if !silent && active {
            reviewOutput = sound.routeID
            let warning = "Audio output changed. Check your headphones before continuing."
            if phase == .paused {
                // Losing headphones after Pause also invalidates lock-screen Resume.
                message = warning
                publish(.paused)
            } else {
                pause(warning)
            }
        }
        cancelPreview()
    }
    func interrupt() {
        pause("Playback paused. Continue when you’re ready.")
        cancelPreview()
    }
    private func stopPreviewTask() {
        preview?.cancel(); preview = nil; testLabel = ""
    }
    func cancelPreview() {
        stopPreviewTask()
        if phase != .playing { sound.close() }
    }
    func testSound() {
        if preview != nil || !testLabel.isEmpty { cancelPreview(); return }
        guard !silent, phase != .playing else { return }
        do { try sound.prepare() } catch { testLabel = "Unavailable · Dismiss";return }
        preview = Task { [weak self] in
            guard let self, !Task.isCancelled else { return }
            if self.voice {
                guard self.sound.say("test") else { self.outputChanged(); return }
                self.testLabel = "Voice"; try? await Task.sleep(for:.seconds(2))
            }
            for i in 0..<3 {
                if Task.isCancelled { return }
                guard self.sound.activeOutput == self.sound.routeID else { self.outputChanged(); return }
                let spatial = self.options.mode == .spatial
                self.testLabel = spatial ? ["Left","Right","Center"][i] : "Center"
                self.sound.ring([330,392,294][i],side:spatial ? [-1,1,0][i] : 0)
                try? await Task.sleep(for:.milliseconds(1700))
            }
            if !Task.isCancelled { self.cancelPreview() }
        }
    }
}
