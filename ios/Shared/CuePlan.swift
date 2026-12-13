import Foundation

struct Cue: Equatable {
    let atMs: Int
    var at: Double { Double(atMs) / 1000 }
    let pitch: Int
    let side: Int
    let gain: Double
}

/// Shared score for the audio, light and taps. Playback positions are in seconds.
struct CuePlan: Codable, Equatable {
    var duration = 30
    var spatial = true
    var spoken = false
    var anchor = "hands"
    var length: Double { Double(duration) }
    var third: Double { length / 3 }
    private var finishMs: Int { duration * 1000 - 2650 }
    var prompts: [(at: Double, name: String)] {
        guard spoken else { return [] }
        return [(0, "chime"), (third, anchor), (2 * third, "room"), (Double(finishMs) / 1000, "finish")]
    }

    // Some cues mark a transition for the cursor and optional taps without playing audio.
    var notes: [Cue] { cues.filter { $0.gain > 0 } }
    var cues: [Cue] {
        // Match CovePlan's millisecond clock. Summing fractional seconds can put
        // a note just before its own seek position or shorten the tap window.
        let thirdMs = duration * 1000 / 3
        var result: [Cue] = []
        for section in 0...1 {
            let first = section == 0
            var t = spoken ? (first ? 3000 : 4500) : 180
            var i = 0
            // Give the last centered note time to fade before listening outside the app.
            let cutoff = thirdMs - (first ? 850 : 2000)
            while t < cutoff {
                let pitch = first ? [330,392,294,370,330,247][i % 6] : [294,247,220][i % 3]
                let side = first && spatial ? [-1,1,0,1,-1,0][i % 6] : 0
                result.append(Cue(atMs: section * thirdMs + t, pitch: pitch, side: side, gain: first ? 1 : 0.60))
                t += first ? 2760 : 4600
                i += 1
            }
        }
        result.append(Cue(atMs: 2 * thirdMs, pitch: 294, side: 0, gain: 0))
        if !spoken { result.append(Cue(atMs: finishMs, pitch: 262, side: 0, gain: 0.6)) }
        return result
    }
}

struct CueCursor {
    private let cues: [Cue]
    private var prompts: [(at: Double, name: String)]
    private var index = 0
    private var lastCue: Double?
    private var lastPrompt: Double?
    private static let maxLateMs = 150

    /// Only Resume carries delivery history. A deliberate Repeat can replay a boundary.
    init(_ plan: CuePlan, from offset: Double = 0, resuming previous: CueCursor? = nil) {
        lastCue = previous?.lastCue
        lastPrompt = previous?.lastPrompt
        let cueStart = max(offset, lastCue?.nextUp ?? 0)
        let promptStart = max(offset, lastPrompt?.nextUp ?? 0)
        cues = plan.cues.filter { $0.at >= cueStart }
        prompts = plan.prompts.filter { $0.at >= promptStart }
    }

    mutating func takePrompt(at position: Double) -> String? {
        while let prompt = prompts.first, prompt.at <= position {
            prompts.removeFirst()
            if position < prompt.at + 0.5 {
                lastPrompt = prompt.at
                return prompt.name
            }
        }
        return nil
    }

    /// At most one tap per poll. Never replay a burst of missed cues.
    mutating func take(at position: Double) -> Cue? {
        while index < cues.count, cues[index].at <= position {
            let cue = cues[index]
            index += 1
            // Adding elapsed seconds to a seek can round one representable value higher.
            let deadline = Double(cue.atMs + Self.maxLateMs) / 1000
            if position <= deadline.nextUp {
                lastCue = cue.at
                return cue
            }
        }
        return nil
    }
}

enum Playback: String, Codable { case idle, playing, paused, finished }
enum Request: String, Codable { case read, start, pause, resume, stop, next, repeatStep }

struct Snapshot: Codable {
    var state: Playback = .idle
    var plan = CuePlan()
    var origin = 0.0
    var offset = 0.0
    var revision = 0.0
    // The first revision of this session and of this pass through the score.
    // Optional so an older phone's snapshot still decodes.
    var sessionRevision: Double?
    var cueRevision: Double?
    var wristTaps: Bool?
    static let lead = 0.60
    static let pairedLead = 1.60
    static let wakeLead = 2.60
    static func leadTime(paired: Bool, background: Bool) -> Double {
        guard paired else { return lead }
        return background ? wakeLead : pairedLead
    }
    func position(now: Double) -> Double {
        min(plan.length, offset + (state == .playing ? max(0, now-origin) : 0))
    }
    func permits(_ request: Request) -> Bool {
        switch request {
        case .read: return true
        case .start: return state == .idle || state == .finished
        case .resume: return state == .paused
        case .pause: return state == .playing
        case .stop, .next, .repeatStep: return state == .paused || state == .playing
        }
    }
    func accepts(_ request: Request, revision expected: Double, sent: Double, now: Double,
                 activeRevisions: Set<Double> = []) -> Bool {
        guard abs(now-sent) <= 4, permits(request) else { return false }
        switch request {
        case .read, .start: return true
        case .stop:
            // End can overtake a Pause, Resume or seek, but never cross a session boundary.
            return expected == revision || activeRevisions.contains(expected)
        case .pause, .resume, .next, .repeatStep: return expected == revision
        }
    }
}

#if DEBUG && targetEnvironment(simulator)
/// Rehearsal logs are disabled in production and on physical devices.
enum Trace {
    // A short-lived marker lets a Watch-triggered cold launch join a rehearsal
    // even if the simulator has restarted iOS without the initial launch flags.
    static let pairedRun = FileManager.default.fileExists(atPath:URL.documentsDirectory.appending(path:".cove-pair-test").path)
    static var enabled: Bool { pairedRun || ProcessInfo.processInfo.arguments.contains("-CoveTrace") }
    static func note(_ kind: String, _ cue: Double = 0, _ observed: Double = 0) {
        guard enabled else { return }
        let file = URL.documentsDirectory.appending(path: "trace.csv")
        let line = "\(kind),\(Date().timeIntervalSince1970),\(cue),\(observed)\n"
        if !FileManager.default.fileExists(atPath: file.path) {
            try? "event,epoch_s,target_s,observed_s\n".write(to:file,atomically:true,encoding:.utf8)
        }
        if let handle = try? FileHandle(forWritingTo:file) {
            defer { try? handle.close() }
            _ = try? handle.seekToEnd()
            try? handle.write(contentsOf:Data(line.utf8))
        }
    }
}
#endif
