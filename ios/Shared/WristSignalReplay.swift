#if DEBUG && (targetEnvironment(simulator) || os(macOS))
/// An isolated Watch experiment. Its only app inputs are bundled fictional examples.
/// Provisional values and scoring rules are in docs/watch-check-in.md.
enum WristSignalReplay {
    enum Rule: CaseIterable { case pulse, pulseAndMotion, withQuietLeadIn }
    enum Decision: Equatable { case unavailable, noMatch, ask(receivedAt: Int) }

    struct Window: Equatable {
        let end: Int
        var received: Int?
        var pulse: Double?
        var motion: Double?
        var quality: Double = 1
        var worn = true
    }

    private static let interval = 30
    private static let maxDelay = 30
    private static let minimumQuality = 0.8
    private static let pulseRange = 30.0...210.0
    private static let change = 15.0
    private static let quietPulse = 8.0
    private static let quietMotion = 0.12

    static func evaluate(_ windows: [Window], reference: Double?, rule: Rule = .withQuietLeadIn) -> Decision {
        guard let reference, pulseRange.contains(reference) else { return .unavailable }
        let count = rule == .withQuietLeadIn ? 4 : 2
        let required = windows.suffix(count)
        guard required.count == count else { return .unavailable }

        var previousEnd: Int?
        var previousReceipt: Int?
        var direction: Bool?
        var matches = true
        for (index, sample) in required.enumerated() {
            guard sample.worn, (minimumQuality...1).contains(sample.quality),
                  let pulse = sample.pulse, pulseRange.contains(pulse),
                  sample.end >= interval, let received = sample.received, received >= sample.end,
                  received - sample.end <= maxDelay else { return .unavailable }
            if let previousEnd, sample.end - previousEnd != interval { return .unavailable }
            if let previousReceipt, received < previousReceipt { return .unavailable }
            previousEnd = sample.end
            previousReceipt = received

            if rule != .pulse {
                guard let motion = sample.motion, motion.isFinite, motion >= 0 else { return .unavailable }
                if motion > quietMotion { matches = false }
            }
            let delta = pulse - reference
            if index < count - 2 {
                if abs(delta) > quietPulse { matches = false }
            } else {
                let rising = delta > 0
                if abs(delta) < change || (direction != nil && direction != rising) { matches = false }
                direction = rising
            }
        }
        guard let previousReceipt else { return .unavailable }
        return matches ? .ask(receivedAt: previousReceipt) : .noMatch
    }

    // Screen demo cases are deliberately distinct from the held-out scoring suite.
    static func example(_ name: String) -> Decision {
        let reference = 76.0
        var windows = [
            Window(end: 30, received: 31, pulse: 74, motion: 0.04),
            Window(end: 60, received: 63, pulse: 78, motion: 0.08),
            Window(end: 90, received: 94, pulse: 94, motion: 0.07),
            Window(end: 120, received: 123, pulse: 97, motion: 0.04)
        ]
        switch name {
        case "rise", "suspense": break
        case "fall": windows[2].pulse = 59; windows[3].pulse = 55
        case "walk": windows[1].motion = 1.6
        case "late": windows[3].received = 168
        case "missing": windows[2].pulse = nil
        default: return .unavailable
        }
        return evaluate(windows, reference: reference)
    }
}
#endif
