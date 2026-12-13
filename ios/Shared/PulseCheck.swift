import Foundation

/// Private, retrospective signal comparison. No link to the player, haptics or timer.
/// All cutoffs are provisional engineering choices. See docs/pulse-check.md.
struct PulseCheck {
    enum Activity: Equatable { case still, walking }

    /// Core Motion flags can overlap (for example, a vehicle stopped at a light).
    static func classify(confident: Bool, still: Bool, walking: Bool, other: Bool) -> Activity? {
        guard confident, !other, still != walking else { return nil }
        return walking ? .walking : .still
    }

    struct Reference {
        let center: Double
        let threshold: Double
        static let maximum = 60

        /// Newest first. Quiet samples and daily walking averages never share a reference.
        init?(_ values: [Double], activity: Activity) {
            let recent = Array(values.prefix(Self.maximum))
            guard recent.count >= (activity == .still ? 12 : 7),
                  recent.allSatisfy(PulseCheck.range.contains) else { return nil }
            let middle = Self.median(recent)
            let mad = Self.median(recent.map { abs($0 - middle) })
            center = middle
            threshold = max(activity == .still ? 15 : 25, 4 * 1.4826 * mad)
        }

        private static func median(_ values: [Double]) -> Double {
            let sorted = values.sorted()
            let i = sorted.count / 2
            return (sorted[(sorted.count - 1) / 2] + sorted[i]) / 2
        }
    }

    struct History {
        let still: Reference?
        let walking: Reference?

        init(still: [Double], walking: [Double]) {
            self.still = Reference(still, activity: .still)
            self.walking = Reference(walking, activity: .walking)
        }

        subscript(_ activity: Activity) -> Reference? { activity == .still ? still : walking }
    }

    enum Finding: Equatable {
        case insufficient, compared, higher, lower, both

        mutating func record(first: Int, second: Int) {
            if first == 1 && second == 1 {
                self = self == .lower || self == .both ? .both : .higher
            } else if first == -1 && second == -1 {
                self = self == .higher || self == .both ? .both : .lower
            } else if self == .insufficient {
                self = .compared
            }
        }
    }

    struct Review: Equatable {
        fileprivate(set) var still: Finding = .insufficient
        fileprivate(set) var walking: Finding = .insufficient
        subscript(_ activity: Activity) -> Finding {
            get { activity == .still ? still : walking }
            set { if activity == .still { still = newValue } else { walking = newValue } }
        }
    }

    enum Status: Equatable {
        case waiting, settling, recovery, missingHistory(Activity), observing(Activity)
    }

    static let duration = 900.0
    static let range = 30.0...210.0
    static let maxMotionGap = 1.0
    static let maxCadenceAge = 12.0
    static let walkingCadence = 0.9...2.15  // steps per second
    static let cadenceTolerance = 0.18
    static let recovery = 90.0
    static let maxPulseAge = 15.0
    static let spacing = 20.0...360.0
    private static let maxAcceleration = 0.35 // gravity-free m/s² at rest
    private static let maxRotation = 0.4      // radians per second at rest
    private static let maxWalkAcceleration = 9.0
    private static let maxWalkRotation = 5.0

    let history: History
    let started: Double
    private(set) var review = Review()
    private var activity: Activity?
    private var lastActivityUpdate: Double?
    private var cadence: (rate: Double, time: Double)?
    private var referenceCadence: Double?
    private var recoveryUntil: Double
    private var lastMotion: Double?
    private var stableSince: Double?
    private var lastPulse: Double?
    private var first: (time: Double, direction: Int)?

    init(history: History, started: Double) {
        self.history = history
        self.started = started
        recoveryUntil = started
    }

    func inWindow(_ time: Double) -> Bool {
        time.isFinite && time >= started && time < started + Self.duration
    }

    private mutating func invalidate() {
        stableSince = nil
        first = nil
        referenceCadence = nil
    }

    mutating func activity(_ value: Activity?, at time: Double, since: Double) {
        guard inWindow(time), since.isFinite, since <= time,
              lastActivityUpdate.map({ time >= $0 }) ?? true else {
            activity = nil
            cadence = nil
            invalidate()
            return
        }
        lastActivityUpdate = time
        // A new segment can have the same label after an unobserved interruption.
        // Never join a pair across that boundary.
        let restarted = stableSince.map { since > $0 } ?? false
        if activity != value || value == nil || restarted {
            invalidate()
            cadence = nil
        }
        // Allow recovery even if a walk ended just before this check began.
        if value == .still {
            recoveryUntil = max(recoveryUntil, since + Self.recovery)
            if activity == .walking { recoveryUntil = max(recoveryUntil, time + Self.recovery) }
        }
        activity = value
    }

    /// Motion activity updates are change events. A walk also needs recent independent steps.
    mutating func steps(_ rate: Double?, measured: Double, received: Double) {
        guard inWindow(received), measured >= started,
              (0...Self.maxCadenceAge).contains(received - measured),
              cadence.map({ measured > $0.time }) ?? true, let rate, rate.isFinite, rate >= 0 else {
            cadence = nil
            invalidate()
            return
        }
        if rate > 0 { recoveryUntil = max(recoveryUntil, measured + Self.recovery) }
        if activity == .walking {
            if !Self.walkingCadence.contains(rate)
                || cadence.map({ measured - $0.time > Self.maxCadenceAge }) == true
                || referenceCadence.map({ abs(rate - $0) > Self.cadenceTolerance }) == true {
                invalidate()
            }
        } else if rate > 0 {
            invalidate()
        }
        cadence = (rate, measured)
    }

    private func cadenceValid(_ time: Double) -> Bool {
        guard let cadence else { return false }
        return Self.walkingCadence.contains(cadence.rate)
            && (0...Self.maxCadenceAge).contains(time - cadence.time)
    }

    mutating func motion(acceleration: Double, rotation: Double, at time: Double) {
        guard inWindow(time), let activity, let lastActivityUpdate, time >= lastActivityUpdate,
              acceleration.isFinite, rotation.isFinite,
              acceleration >= 0, rotation >= 0,
              lastMotion.map({ time > $0 && time - $0 <= Self.maxMotionGap }) ?? true else {
            invalidate()
            if let previous = lastMotion, time > previous && inWindow(time) { lastMotion = time }
            return
        }
        lastMotion = time
        switch activity {
        case .still:
            guard time >= recoveryUntil, acceleration <= Self.maxAcceleration,
                  rotation <= Self.maxRotation else { invalidate(); return }
        case .walking:
            guard cadenceValid(time), acceleration <= Self.maxWalkAcceleration,
                  rotation <= Self.maxWalkRotation else { invalidate(); return }
            if referenceCadence == nil { referenceCadence = cadence?.rate }
        }
        if stableSince == nil { stableSince = time }
    }

    func status(at time: Double) -> Status {
        guard inWindow(time), let activity, let lastMotion,
              (0...Self.maxMotionGap).contains(time - lastMotion) else { return .waiting }
        if history[activity] == nil { return .missingHistory(activity) }
        if activity == .still && time < recoveryUntil { return .recovery }
        if activity == .walking && !cadenceValid(time) { return .waiting }
        guard let stableSince, time - stableSince >= Self.lead(activity) else { return .settling }
        return .observing(activity)
    }

    private static func lead(_ activity: Activity) -> Double { activity == .still ? 15 : 30 }

    /// Pulse metadata must agree with the activity stream. Missing data breaks a pair.
    /// A completed comparison belongs to this review only, never to the next session.
    mutating func pulse(_ bpm: Double?, context: Activity?, measured: Double, received: Double) {
        guard let context, status(at: received) == .observing(context), let reference = history[context],
              let stableSince, measured - stableSince >= Self.lead(context),
              let bpm, Self.range.contains(bpm), (0...Self.maxPulseAge).contains(received - measured),
              lastPulse.map({ measured > $0 }) ?? true else { first = nil; return }
        lastPulse = measured
        let delta = bpm - reference.center
        let direction = delta >= reference.threshold ? 1 : delta <= -reference.threshold ? -1 : 0
        if let first {
            let gap = measured - first.time
            if Self.spacing.contains(gap) {
                review[context].record(first: first.direction, second: direction)
            } else if gap < Self.spacing.lowerBound && first.direction == direction {
                return
            }
        }
        first = (measured, direction)
    }
}

/// A deliberately scheduled one-shot wrist start. No physiology, reachability,
/// check-in answer or reply timeout is accepted as input.
struct WristTapTimer {
    enum Delay: Int, CaseIterable { case short = 30, minute = 60 }
    enum Effect: Equatable { case waiting(Int), start, cancelled, none }
    private static let lateLimit = 1.0
    let deadline: Double
    private var lastTick: Double
    private var finished = false

    init(_ delay: Delay, now: Double) {
        deadline = now + Double(delay.rawValue)
        lastTick = now
    }

    mutating func cancel() { finished = true }

    mutating func tick(at now: Double, frontmost: Bool, idle: Bool) -> Effect {
        guard !finished else { return .none }
        guard frontmost, idle, now.isFinite, now >= lastTick, now - deadline <= Self.lateLimit else {
            cancel()
            return .cancelled
        }
        lastTick = now
        guard now >= deadline else { return .waiting(Int(ceil(deadline - now))) }
        cancel()
        return .start
    }
}
