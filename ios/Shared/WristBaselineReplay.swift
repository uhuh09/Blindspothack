#if DEBUG && (targetEnvironment(simulator) || os(macOS))
/// Offline, one decision per invented trial. No HealthKit, timers, storage or playback.
/// The provisional comparison and controls are specified in Tools/WatchBaseline/README.md.
struct WristBaselineReplay {
    typealias Window = WristSignalReplay.Window
    typealias Decision = WristSignalReplay.Decision

    private static let baselineCount = 20
    private static let observationCount = 4
    private static let marginBPM = 3.0
    private static let robustScale = 1.4826
    private static let deviations = 4.0
    private static let interval = 30

    private var history: [Double] = []
    private var recent: [Window] = []
    private var previous: Window?
    private var finished = false

    /// Supply consecutive 30-second windows in receipt order. A gap invalidates this trial.
    /// Start a new trial with a fresh baseline. Never splice observations across a gap.
    mutating func receive(_ sample: Window, charging: Bool = false) -> Decision {
        guard !finished else { return .unavailable }
        guard !charging, sample.worn, (0.8...1).contains(sample.quality),
              let pulse = sample.pulse, (30...210).contains(pulse),
              let motion = sample.motion, motion.isFinite, motion >= 0,
              sample.end >= Self.interval,
              let receipt = sample.received, receipt >= sample.end,
              receipt - sample.end <= Self.interval else { return invalidate() }
        if let previous, let received = previous.received {
            guard sample.end - previous.end == Self.interval, receipt >= received else {
                return invalidate()
            }
        }
        previous = sample
        if history.count < Self.baselineCount {
            guard motion <= 0.12 else { return invalidate() }
            history.append(pulse)
            return .unavailable
        }
        recent.append(sample)
        guard recent.count == Self.observationCount else { return .unavailable }
        finished = true

        let center = Self.median(history)
        let distances = history.map { abs($0 - center) }
        let threshold = max((distances.max() ?? 0) + Self.marginBPM,
                            Self.deviations * Self.robustScale * Self.median(distances))
        // Keep the original minimum shift, direction, motion and quiet minute requirements.
        let decision = WristSignalReplay.evaluate(recent, reference: center)
        guard case .ask = decision else { return decision }
        for window in recent.suffix(2) {
            guard let bpm = window.pulse, abs(bpm - center) >= threshold else { return .noMatch }
        }
        return decision
    }

    private mutating func invalidate() -> Decision {
        finished = true
        return .unavailable
    }

    private static func median(_ samples: [Double]) -> Double {
        let sorted = samples.sorted()
        let middle = sorted.count / 2
        return (sorted[middle - 1] + sorted[middle]) / 2
    }
}

extension WristSignalReplay {
    /// Only the scenario builder knows the name. The rule sees individual invented readings.
    static func watchDemo(_ name: String) -> Decision {
        switch name {
        case "personal-shift", "personal-suspense", "personal-usual", "personal-late": break
        default: return example(name)
        }
        var prior = (0..<20).map { 74.0 + Double(($0 % 5) - 2) }
        if name == "personal-usual" { prior[4] = 95 }
        let pulses = prior + [73, 75, 94, 96]
        var replay = WristBaselineReplay()
        var result: Decision = .unavailable
        for (index, pulse) in pulses.enumerated() {
            let end = (index + 1) * 30
            let delay = name == "personal-late" && index == pulses.count - 1 ? 31 : 2
            result = replay.receive(Window(end: end, received: end + delay, pulse: pulse, motion: 0.05))
        }
        return result
    }
}
#endif
