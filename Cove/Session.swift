import SwiftUI
import AVFAudio

enum OutputMode: String, CaseIterable, Codable {
    case spatial = "Spatial", centered = "Centered", silent = "Silent"
    var detail: String {
        switch self {
        case .spatial: "Chimes come from the left, right and center."
        case .centered: "Each chime stays in front of you."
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
enum Sheet: String, Identifiable { case settings, about, duration, sound, voice
    var id: String { rawValue }
}

@MainActor final class Session: ObservableObject {
    static let shared = Session()
    @Published var options: Preferences = .saved {
        didSet {
            if options.mode == .silent { voice = false; sound.revoke() }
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
    private var lastNote = -1
    private var ending = false
    private var started = 0.0
    var active: Bool { phase == .playing || phase == .paused }
    var silent: Bool { quiet || options.mode == .silent }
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
        sound.level = options.volume
    }
    var instruction: (String,String) {
        switch phase {
        case .home:
            return ("Take a moment.", options.mode == .silent ? "Three quiet prompts to notice the world around you." : "Follow gentle sounds back to your surroundings.")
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
        if next >= 3 { finish(); return }
        step = next
        message = ""
        if !resume { elapsed = 0; lastNote = -1; ending = false }
        phase = .playing
        if !silent {
            do { try sound.prepare() }
            catch { pause("Sound is unavailable. Try again or choose silence."); return }
            if voice && !sound.canSpeak { outputChanged(); return }
            if !resume || elapsed < 0.4 {
                if voice { sound.say(["chime", options.anchor.rawValue, "room"][step]) }
                if step == 2 { sound.ring(294, gain: 0.4) }
            }
        }
        UIApplication.shared.isIdleTimerDisabled = true
        started = ProcessInfo.processInfo.systemUptime - elapsed
        ticker = Task { [weak self] in
            while !Task.isCancelled {
                self?.advance()
                try? await Task.sleep(for: .milliseconds(75))
            }
        }
    }
    private func advance() {
        guard phase == .playing else { return }
        elapsed = ProcessInfo.processInfo.systemUptime - started
        if elapsed >= stepLength { play(step+1); return }
        guard !silent else { return }
        if step == 2 {
            if !ending && stepLength-elapsed <= 2.65 {
                ending = true
                if voice { sound.say("finish") } else { sound.ring(262,gain:0.6) }
            }
            return
        }
        let first = step == 0
        let delay = voice ? (first ? 3.0 : 4.5) : 0.18
        guard elapsed >= delay, elapsed < stepLength-0.85 else { return }
        let i = Int((elapsed-delay)/(first ? 2.76 : 4.6))
        guard i != lastNote else { return }
        lastNote = i
        direction = first && options.mode == .spatial ? [-1,1,0,1,-1,0][i%6] : 0
        sound.ring(first ? [330,392,294,370,330,247][i%6] : [294,247,220][i%3],
                   side: direction, gain: first ? 1 : 0.6)
        pulse += 1
    }
    func pause(_ info: String = "") {
        guard phase == .playing else { return }
        phase = .paused; message = info
        halt()
    }
    func finish() { phase = .complete; feedback = nil; halt() }
    func home() { halt(); phase = .home; step = 0; elapsed = 0; quiet = false; feedback = nil; message = "" }
    func silence() { quiet = true; sound.close(); play(step) }
    private func halt() {
        ticker?.cancel(); ticker = nil
        sound.close()
        UIApplication.shared.isIdleTimerDisabled = false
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
