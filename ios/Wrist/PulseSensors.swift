import CoreMotion
import HealthKit

/// Permissioned, read-only and bounded to one user-started Watch session.
/// Never starts a workout, persists an anchor or transfers a reading.
@MainActor
final class PulseSensors {
    enum Issue: Error { case unavailable, history, motion, delivery }
    enum Event {
        case activity(PulseCheck.Activity?, Double, Double)
        case cadence(Double?, Double, Double)
        case motion(Double, Double, Double)
        case failed
    }

    private let store = HKHealthStore()
    private let heart = HKQuantityType(.heartRate)
    private let walking = HKQuantityType(.walkingHeartRateAverage)
    private let motion = CMMotionManager()
    private let activity = CMMotionActivityManager()
    private let steps = CMPedometer()
    private let beats = HKUnit.count().unitDivided(by: .minute())
    private var stopped = false

    static var motionAuthorized: Bool {
        let state = CMMotionActivityManager.authorizationStatus()
        return state != .denied && state != .restricted
    }

    func prepare() async throws -> PulseCheck.History {
        guard HKHealthStore.isHealthDataAvailable(), motion.isDeviceMotionAvailable,
              CMMotionActivityManager.isActivityAvailable() else { throw Issue.unavailable }
        try await store.requestAuthorization(toShare: [], read: [heart, walking])
        try Task.checkCancellation()
        let end = Date()
        let calendar = Calendar.current
        let today = calendar.startOfDay(for: end)
        // Each stream can operate without permission or data for the other.
        let quiet = (try? await history(heart, from: end.addingTimeInterval(-48 * 3600), to: end, limit: 300)) ?? []
        try Task.checkCancellation()
        let daily = (try? await history(walking, from: today.addingTimeInterval(-29 * 86400),
                                        to: today, limit: 60)) ?? []
        try Task.checkCancellation()
        var previous: Date?
        var rest: [Double] = []
        for sample in quiet where fromWatch(sample) && context(sample) == .sedentary {
            guard previous.map({ $0.timeIntervalSince(sample.endDate) >= 30 }) ?? true else { continue }
            previous = sample.endDate
            rest.append(sample.quantity.doubleValue(for: beats))
            if rest.count == PulseCheck.Reference.maximum { break }
        }
        var days = Set<Date>()
        var averages: [Double] = []
        for sample in daily where appleGenerated(sample) {
            let day = calendar.startOfDay(for: sample.startDate)
            guard days.insert(day).inserted else { continue }
            averages.append(sample.quantity.doubleValue(for: beats))
            if averages.count == 28 { break }
        }
        let reference = PulseCheck.History(still: rest, walking: averages)
        guard reference.still != nil || reference.walking != nil else { throw Issue.history }
        return reference
    }

    private func history(_ type: HKQuantityType, from: Date, to: Date, limit: Int) async throws -> [HKQuantitySample] {
        let period = HKQuery.predicateForSamples(withStart: from, end: to, options: [.strictStartDate, .strictEndDate])
        return try await HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: type, predicate: period)],
            sortDescriptors: [SortDescriptor(\HKQuantitySample.endDate, order: .reverse)],
            limit: limit
        ).result(for: store)
    }

    private func context(_ sample: HKQuantitySample) -> HKHeartRateMotionContext? {
        guard let value = sample.metadata?[HKMetadataKeyHeartRateMotionContext] as? NSNumber else { return nil }
        return HKHeartRateMotionContext(rawValue: value.intValue)
    }

    private func appleGenerated(_ sample: HKQuantitySample) -> Bool {
        (sample.metadata?[HKMetadataKeyWasUserEntered] as? NSNumber)?.boolValue != true
            && sample.sourceRevision.source.bundleIdentifier.hasPrefix("com.apple.")
    }

    private func fromWatch(_ sample: HKQuantitySample) -> Bool {
        appleGenerated(sample) && sample.sourceRevision.productType?.hasPrefix("Watch") == true
            && sample.device?.manufacturer == "Apple Inc."
    }

    func observeMotion(_ consume: @escaping @MainActor (Event) -> Void) {
        motion.deviceMotionUpdateInterval = 0.1
        motion.startDeviceMotionUpdates(to: .main) { sample, error in
            guard let sample, error == nil else {
                Task { @MainActor in consume(.failed) }
                return
            }
            let a = sample.userAcceleration
            let r = sample.rotationRate
            let acceleration = sqrt(a.x * a.x + a.y * a.y + a.z * a.z) * 9.80665
            let rotation = sqrt(r.x * r.x + r.y * r.y + r.z * r.z)
            let time = sample.timestamp
            Task { @MainActor in consume(.motion(acceleration, rotation, time)) }
        }
        activity.startActivityUpdates(to: .main) { sample in
            guard let sample else {
                Task { @MainActor in consume(.failed) }
                return
            }
            let context = PulseCheck.classify(
                confident: sample.confidence == .high, still: sample.stationary, walking: sample.walking,
                other: sample.unknown || sample.automotive || sample.running || sample.cycling
            )
            let now = ProcessInfo.processInfo.systemUptime
            let since = now + sample.startDate.timeIntervalSinceNow
            Task { @MainActor in consume(.activity(context, now, since)) }
        }
        if CMPedometer.isStepCountingAvailable() {
            // Some watches omit instantaneous cadence. Fall back to two fresh
            // cumulative step totals, never to an assumed pace.
            steps.startUpdates(from: Date()) { [weak self] data, error in
                let received = ProcessInfo.processInfo.systemUptime
                let measured = data.map { received + $0.endDate.timeIntervalSinceNow }
                let count = data?.numberOfSteps.intValue
                let rate = data?.currentCadence?.doubleValue
                let valid = error == nil
                Task { @MainActor in
                    guard let self, !self.stopped else { return }
                    guard valid, let measured, let count else {
                        self.previousStep = nil
                        consume(.cadence(nil, received, received))
                        return
                    }
                    let measuredRate = self.stepRate(count: count, time: measured, reported: rate)
                    consume(.cadence(measuredRate, measured, received))
                }
            }
        }
    }

    private var previousStep: (count: Int, time: Double)?
    private func stepRate(count: Int, time: Double, reported: Double?) -> Double? {
        defer { previousStep = (count, time) }
        guard let previousStep else { return reported }
        let interval = time - previousStep.time
        guard count >= previousStep.count, interval > 0, interval <= PulseCheck.maxCadenceAge else { return nil }
        return reported ?? Double(count - previousStep.count) / interval
    }

    func stop() {
        stopped = true
        motion.stopDeviceMotionUpdates()
        activity.stopActivityUpdates()
        steps.stopUpdates()
        previousStep = nil
    }

    func observePulse(_ consume: @escaping @MainActor (Double?, PulseCheck.Activity?, Double, Double) -> Void) async throws {
        let start = Date()
        let uptime = ProcessInfo.processInfo.systemUptime
        let period = HKQuery.predicateForSamples(withStart: start, end: nil, options: .strictStartDate)
        let query = HKAnchoredObjectQueryDescriptor(
            predicates: [.quantitySample(type: heart, predicate: period)], anchor: nil
        )
        for try await update in query.results(for: store) {
            try Task.checkCancellation()
            guard update.deletedObjects.isEmpty else { throw Issue.delivery }
            let now = Date()
            let received = ProcessInfo.processInfo.systemUptime
            guard abs(now.timeIntervalSince(start) - (received - uptime)) <= 2 else { throw Issue.delivery }
            for sample in update.addedSamples.sorted(by: { $0.endDate < $1.endDate }) {
                let valid = fromWatch(sample) && sample.startDate >= start
                    && (0...PulseCheck.maxPulseAge).contains(sample.endDate.timeIntervalSince(sample.startDate))
                let measured = received - now.timeIntervalSince(sample.endDate)
                let expected: PulseCheck.Activity? = switch context(sample) {
                case .sedentary: .still
                case .active: .walking
                default: nil
                }
                consume(valid ? sample.quantity.doubleValue(for: beats) : nil, expected, measured, received)
            }
        }
        try Task.checkCancellation()
        throw Issue.delivery
    }
}
