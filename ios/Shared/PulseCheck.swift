import Foundation

/// One explicitly requested quiet period. Inputs use seconds on the same monotonic clock.
/// Provisional engineering settings, described in docs/pulse-check.md. No symptom inference.
struct PulseChange {
    struct Reference {
        let center: Double
        let threshold: Double
        static let minimum = 12
        static let maximum = 60

        /// Most recent first. The adapter admits only historical sedentary Watch readings.
        init?(_ history: [Double]) {
            let values = Array(history.prefix(Self.maximum))
            guard values.count >= Self.minimum, values.allSatisfy(PulseChange.range.contains) else { return nil }
            let middle = Self.median(values)
            let mad = Self.median(values.map { abs($0 - middle) })
            center = middle
            threshold = max(15, 4 * 1.4826 * mad)
        }

        private static func median(_ values: [Double]) -> Double {
            let sorted = values.sorted()
            return (sorted[(sorted.count - 1) / 2] + sorted[sorted.count / 2]) / 2
        }
    }

    static let range = 30.0...210.0
    static let quietLead = 15.0
    static let maximumMotionGap = 1.0
    static let maximumAcceleration = 0.35 // m/s², instantaneous gravity-free magnitude
    static let maximumDelay = 15.0
    static let spacing = 20.0...360.0

    let reference: Reference
    private var stillSince: Double?
    private var lastMotion: Double?
    private var lastPulse: Double?
    private var first: (time: Double, rising: Bool)?
    private(set) var matched = false

    init(reference: Reference) { self.reference = reference }

    func isQuiet(at now: Double) -> Bool {
        guard let lastMotion, let stillSince else { return false }
        return (0...Self.maximumMotionGap).contains(now - lastMotion) && now - stillSince >= Self.quietLead
    }

    func freshMatch(at now: Double) -> Bool {
        guard matched, let lastPulse else { return false }
        return isQuiet(at: now) && (0...Self.maximumDelay).contains(now - lastPulse)
    }

    func confirming(at now: Double) -> Bool {
        guard let first else { return false }
        return isQuiet(at: now) && now - first.time <= Self.spacing.upperBound
    }

    mutating func motion(_ acceleration: Double, at time: Double) {
        guard time.isFinite, time >= 0, (0...Self.maximumAcceleration).contains(acceleration),
              lastMotion.map({ time > $0 && time - $0 <= Self.maximumMotionGap }) ?? true else {
            stillSince = nil
            lastMotion = nil
            resetEvidence()
            return
        }
        if stillSince == nil { stillSince = time }
        lastMotion = time
    }

    mutating func resetEvidence() {
        first = nil
        matched = false
    }

    /// A second independent observation must agree. Even during the countdown a
    /// normal, invalid, reversed or delayed reading withdraws the candidate.
    mutating func pulse(_ bpm: Double?, measured: Double, received: Double) {
        guard let bpm, Self.range.contains(bpm), measured.isFinite,
              (0...Self.maximumDelay).contains(received - measured),
              lastPulse.map({ measured > $0 }) ?? true,
              let stillSince, measured - stillSince >= Self.quietLead, isQuiet(at: received) else {
            resetEvidence()
            return
        }
        lastPulse = measured
        let delta = bpm - reference.center
        guard abs(delta) >= reference.threshold else { resetEvidence(); return }
        let rising = delta > 0
        if let first, first.rising == rising, measured - first.time <= Self.spacing.upperBound {
            if measured - first.time >= Self.spacing.lowerBound { matched = true }
        } else {
            matched = false
            first = (measured, rising)
        }
    }
}

/// The detector only supplies evidence. A separate single-use gate applies the
/// user's choice for this run and can request only the local wrist exercise.
struct PulseGate {
    enum Choice { case ask, automaticTaps }
    enum Effect: Equatable { case none, alert, offer, wristTaps, expired, cancelled }
    static let duration = 15.0 * 60
    static let countdown = 5.0
    private static let maximumLateness = 1.0
    private static let wakeWindow = 10.0
    let choice: Choice
    let started: Double
    private(set) var deadline: Double?
    private(set) var finished = false
    private var lastTick: Double?
    private(set) var alertedAt: Double?

    init(choice: Choice, started: Double) {
        self.choice = choice
        self.started = started
    }

    mutating func cancel() {
        finished = true
        deadline = nil
    }

    mutating func tick(at now: Double, eligible: Bool, matched: Bool, active: Bool = true) -> Effect {
        guard !finished else { return .none }
        guard now.isFinite, now >= started, now >= (lastTick ?? started), eligible else {
            cancel()
            return .cancelled
        }
        lastTick = now
        guard now - started < Self.duration else { cancel(); return .expired }
        if let deadline {
            guard active, matched, now - deadline <= Self.maximumLateness else {
                cancel()
                return .cancelled
            }
            guard now >= deadline else { return .none }
            cancel()
            return .wristTaps
        }
        // While frontmost with the display asleep, one requested cue may
        // invite a glance. No question or countdown until the app is active.
        if let alertedAt {
            guard matched, now - alertedAt <= Self.wakeWindow else { cancel(); return .cancelled }
            guard active else { return .none }
        }
        guard matched else { return .none }
        guard active else {
            alertedAt = now
            return .alert
        }
        switch choice {
        case .ask:
            cancel()
            return .offer
        case .automaticTaps:
            guard now + Self.countdown < started + Self.duration else { cancel(); return .expired }
            deadline = now + Self.countdown
            return .none
        }
    }
}
