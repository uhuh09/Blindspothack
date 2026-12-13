import Foundation

struct Cue: Equatable {
    let at: Double
    let pitch: Int
    let side: Int
    let gain: Double
}

/// The sole score for PCM, light, phone taps and wrist taps. Times in seconds.
struct CuePlan: Codable, Equatable {
    var duration = 30
    var spatial = true
    var spoken = false
    var anchor = "hands"
    var length: Double { Double(duration) }
    var third: Double { length / 3 }
    var cues: [Cue] {
        var result: [Cue] = []
        for section in 0...1 {
            let first = section == 0
            var t = spoken ? (first ? 3.0 : 4.5) : 0.18
            var i = 0
            while t < third - 0.85 {
                let pitch = first ? [330,392,294,370,330,247][i % 6] : [294,247,220][i % 3]
                let side = first && spatial ? [-1,1,0,1,-1,0][i % 6] : 0
                result.append(Cue(at: Double(section)*third + t, pitch: pitch, side: side, gain: first ? 1 : 0.60))
                t += first ? 2.76 : 4.6
                i += 1
            }
        }
        result.append(Cue(at: 2 * third, pitch: 294, side: 0, gain: 0.4))
        if !spoken { result.append(Cue(at: length - 2.65, pitch: 262, side: 0, gain: 0.6)) }
        return result
    }
}

struct CueCursor {
    private let cues: [Cue]
    private var index = 0
    static let maxLate = 0.15

    init(_ plan: CuePlan, from offset: Double = 0) {
        cues = plan.cues.filter { $0.at >= offset }
    }

    /// At most one tap per poll. Never replay a burst of missed cues.
    mutating func take(at position: Double) -> Cue? {
        while index < cues.count, cues[index].at <= position {
            let cue = cues[index]
            index += 1
            if position - cue.at <= Self.maxLate { return cue }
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
    func accepts(_ request: Request, revision expected: Double, sent: Double, now: Double) -> Bool {
        guard abs(now-sent) <= 4 else { return false }
        switch request {
        case .read: return true
        case .start: return state == .idle || state == .finished
        case .resume: return expected == revision && state == .paused
        case .pause: return expected == revision && state == .playing
        default: return expected == revision && (state == .paused || state == .playing)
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
