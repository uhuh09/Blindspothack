import SwiftUI

/// Only the wearer can request the retrospective comparison. This observer
/// never invokes a player, taps the wrist, asks a question or arms a timer.
@MainActor
final class PulseMonitor: ObservableObject {
    enum Screen: Equatable {
        case hidden, setup, preparing, watching, review(PulseCheck.Review), ended(String)
    }
    @Published private(set) var screen: Screen = .hidden
    @Published private(set) var status: PulseCheck.Status = .waiting
    @Published private(set) var secondsLeft = 0
    private(set) var generation = UUID()
    private weak var wrist: WristSession?
    private var check: PulseCheck?
    private var input: PulseSensors?
    private var readings: Task<Void, Never>?
    private var clock: Task<Void, Never>?
    private var active = false
    private var lastMotion: Double?
    private var now: Double { ProcessInfo.processInfo.systemUptime }

    func show() {
        guard screen == .hidden, active else { return }
        screen = .setup
    }

    func focus(_ phase: ScenePhase, idle: Bool) {
        active = phase == .active
        guard idle, phase != .background else { stop(); return }
        if !active, case .review = screen { stop() }
    }

    func begin(wrist: WristSession, setup: UUID) {
        guard setup == generation, screen == .setup, active, wrist.readyForCheck else { return }
        self.wrist = wrist
        screen = .preparing
        let run = generation
        #if DEBUG && targetEnvironment(simulator)
        let reference = PulseCheck.History(still: Array(repeating: 74, count: 18),
                                           walking: Array(repeating: 105, count: 12))
        _ = start(reference, run: run)
        #else
        let sensors = PulseSensors()
        input = sensors
        readings = Task { [weak self] in
            do {
                let history = try await sensors.prepare()
                try Task.checkCancellation()
                guard self?.generation == run else { return }
                // The authorization sheet can temporarily make the app inactive.
                for _ in 0..<30 where self?.active != true { try await Task.sleep(for: .milliseconds(100)) }
                guard self?.start(history, run: run) == true else { return }
                sensors.observeMotion { [weak self] sample in
                    guard let self, self.generation == run else { return }
                    switch sample {
                    case let .activity(value, time, since):
                        self.check?.activity(value, at: time, since: since)
                    case let .cadence(rate, measured, received):
                        self.check?.steps(rate, measured: measured, received: received)
                    case let .motion(a, r, time):
                        self.lastMotion = time
                        self.check?.motion(acceleration: a, rotation: r, at: time)
                    case .failed:
                        self.fail(.motion)
                    }
                }
                try await sensors.observePulse { [weak self] bpm, context, measured, received in
                    guard let self, self.generation == run else { return }
                    self.check?.pulse(bpm, context: context, measured: measured, received: received)
                }
            } catch {
                guard self?.generation == run, !Task.isCancelled else { return }
                self?.fail(error as? PulseSensors.Issue ?? .delivery)
            }
        }
        #endif
    }

    private func start(_ history: PulseCheck.History, run: UUID) -> Bool {
        guard generation == run else { return false }
        guard active, wrist?.beginQuietPeriod(interrupted: { [weak self] in
            if self?.generation == run { self?.stop() }
        }) == true else {
            stop(message: "Open Cove and try again.")
            return false
        }
        check = PulseCheck(history: history, started: now)
        status = .waiting
        secondsLeft = Int(PulseCheck.duration)
        screen = .watching
        clock = Task { [weak self] in
            while !Task.isCancelled && self?.generation == run {
                self?.tick()
                do { try await Task.sleep(for: .milliseconds(250)) } catch { return }
            }
        }
        return true
    }

    private func tick() {
        guard wrist?.readyForCheck == true, let started = check?.started else { stop(); return }
        let time = now
        guard check?.inWindow(time) == true else { stop(message: "Check ended. Readings cleared."); return }
        #if DEBUG && targetEnvironment(simulator)
        advanceDemo(elapsed: time - started)
        let moment = started + Double(simulatedSecond)
        #else
        if time - (lastMotion ?? started) > 5 || !PulseSensors.motionAuthorized { fail(.motion); return }
        let moment = time
        #endif
        let value = check?.status(at: moment) ?? .waiting
        if status != value { status = value }
        let left = Int(ceil(PulseCheck.duration - (time - started)))
        if secondsLeft != left { secondsLeft = left }
    }

    func review(_ run: UUID) {
        guard run == generation, active, screen == .watching, wrist?.readyForCheck == true,
              let check, check.inWindow(now) else { return }
        let outcome = check.review
        stop()
        screen = .review(outcome)
        let reviewID = generation
        clock = Task { [weak self] in
            do { try await Task.sleep(for: .seconds(60)) } catch { return }
            if self?.generation == reviewID { self?.stop() }
        }
    }

    private func fail(_ issue: PulseSensors.Issue) {
        switch issue {
        case .history: stop(message: "Need more readings. Check Heart Rate and Walking Heart Rate Average access in Health.")
        case .unavailable: stop(message: "Heart rate or motion unavailable.")
        case .motion: stop(message: "Check Motion & Fitness access.")
        case .delivery: stop(message: "Check Health access and try again.")
        }
    }

    func stop(message: String? = nil) {
        generation = UUID()
        clock?.cancel()
        clock = nil
        readings?.cancel()
        readings = nil
        input?.stop()
        input = nil
        wrist?.endQuietPeriod()
        wrist = nil
        lastMotion = nil
        check = nil
        screen = message.map(Screen.ended) ?? .hidden
        #if DEBUG && targetEnvironment(simulator)
        simulatedSecond = -1
        #endif
    }

    #if DEBUG && targetEnvironment(simulator)
    private var simulatedSecond = -1
    // Two separate contexts in an accelerated fixture, using the real comparison logic.
    private func advanceDemo(elapsed: Double) {
        guard let start = check?.started else { return }
        let end = min(150, Int(elapsed * 25))
        while simulatedSecond < end {
            simulatedSecond += 1
            let s = simulatedSecond, t = start + Double(s)
            let walking = s >= 60
            if s == 0 { check?.activity(.still, at: t, since: t - 300) }
            if s == 60 { check?.activity(.walking, at: t, since: t) }
            if walking && s % 5 == 0 { check?.steps(1.6, measured: t, received: t) }
            check?.motion(acceleration: walking ? 1.4 : 0.04, rotation: walking ? 0.8 : 0.04, at: t)
            if s == 20 || s == 45 { check?.pulse(94, context: .still, measured: t, received: t) }
            if s == 95 || s == 120 { check?.pulse(106, context: .walking, measured: t, received: t) }
        }
    }
    #endif
}
