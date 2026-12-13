import CoreMotion
import HealthKit

/// No writes, workouts, location access, background delivery, or persisted anchors.
/// HealthKit may provide no data, even after a successful authorization request.
@MainActor
final class PulseSensors {
    enum Issue: Error {
        case unavailable, history, motion, delivery
    }

    private let store = HKHealthStore()
    private let heart = HKQuantityType(.heartRate)
    private let motion = CMMotionManager()
    private let beats = HKUnit.count().unitDivided(by: .minute())
    private let historyDuration: TimeInterval = 48 * 3600
    private let historyLimit = 300
    private let motionInterval: TimeInterval = 0.2
    private let standardGravity = 9.80665

    func prepare() async throws -> PulseChange.Reference {
        guard HKHealthStore.isHealthDataAvailable(), motion.isDeviceMotionAvailable else {
            throw Issue.unavailable
        }
        try await store.requestAuthorization(toShare: [], read: [heart])
        try Task.checkCancellation()
        let end = Date()
        let period = HKQuery.predicateForSamples(withStart: end.addingTimeInterval(-historyDuration),
                                                 end: end, options: [.strictStartDate, .strictEndDate])
        let query = HKSampleQueryDescriptor(
            predicates: [.quantitySample(type: heart, predicate: period)],
            sortDescriptors: [SortDescriptor(\HKQuantitySample.endDate, order: .reverse)],
            limit: historyLimit
        )
        let history = try await query.result(for: store)
        try Task.checkCancellation()
        var previous: Date?
        var values: [Double] = []
        for reading in history where isFromWatch(reading) && context(reading) == .sedentary {
            guard previous.map({ $0.timeIntervalSince(reading.endDate) >= 30 }) ?? true else { continue }
            previous = reading.endDate
            values.append(reading.quantity.doubleValue(for: beats))
            if values.count == PulseChange.Reference.maximum { break }
        }
        guard let reference = PulseChange.Reference(values) else { throw Issue.history }
        return reference
    }

    private func context(_ sample: HKQuantitySample) -> HKHeartRateMotionContext? {
        guard let value = sample.metadata?[HKMetadataKeyHeartRateMotionContext] as? NSNumber else { return nil }
        return HKHeartRateMotionContext(rawValue: value.intValue)
    }

    private func isFromWatch(_ sample: HKQuantitySample) -> Bool {
        // Exclude manual entries, imported files and third-party estimates.
        guard (sample.metadata?[HKMetadataKeyWasUserEntered] as? NSNumber)?.boolValue != true,
              sample.sourceRevision.productType?.hasPrefix("Watch") == true,
              sample.sourceRevision.source.bundleIdentifier.hasPrefix("com.apple."),
              sample.device?.manufacturer == "Apple Inc." else { return false }
        return true
    }

    func observeMotion(_ consume: @escaping @MainActor (Double?, Double) -> Void) {
        motion.deviceMotionUpdateInterval = motionInterval
        let gravity = standardGravity
        motion.startDeviceMotionUpdates(to: .main) { data, error in
            guard let data, error == nil else {
                Task { @MainActor in consume(nil, 0) }
                return
            }
            let a = data.userAcceleration
            let magnitude = sqrt(a.x * a.x + a.y * a.y + a.z * a.z) * gravity
            let time = data.timestamp
            Task { @MainActor in consume(magnitude, time) }
        }
    }

    func stop() { motion.stopDeviceMotionUpdates() }

    /// The owning task cancels this async sequence on Stop or a completed decision.
    func observePulse(_ consume: @escaping @MainActor (Double?, Double, Double) -> Void) async throws {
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
                let valid = isFromWatch(sample) && context(sample) != .active
                    && sample.startDate >= start && sample.endDate.timeIntervalSince(sample.startDate) <= 15
                let measured = received - now.timeIntervalSince(sample.endDate)
                consume(valid ? sample.quantity.doubleValue(for: beats) : nil, measured, received)
            }
        }
        try Task.checkCancellation()
        throw Issue.delivery
    }
}
