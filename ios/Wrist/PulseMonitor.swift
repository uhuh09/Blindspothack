import SwiftUI
import WatchKit

/// A single session in the frontmost Watch app. Nothing here talks to the phone.
@MainActor
final class PulseMonitor: ObservableObject {
    enum Screen: Equatable {
        case hidden, setup, preparing, watching, countdown(Int), offer, ended(String)
    }
    @Published private(set) var screen: Screen = .hidden
    @Published private(set) var status = ""
    @Published private(set) var secondsLeft = 0
    private(set) var automatic = false
    private(set) var simulated = false

    private weak var wrist: WristSession?
    private var detector: PulseChange?
    private var gate: PulseGate?
    private var input: PulseSensors?
    private var readings: Task<Void, Never>?
    private var timer: Task<Void, Never>?
    private(set) var generation = UUID()
    private var active = false
    private var lastMotion: Double?
    private var now: Double { ProcessInfo.processInfo.systemUptime }

    func show() {
        guard screen == .hidden else { return }
        screen = .setup
    }

    func focus(_ phase: ScenePhase, idle: Bool) {
        active = phase == .active
        guard idle, phase != .background else { stop(); return }
        // The Health permission sheet may temporarily make the scene inactive.
        // Lowering the wrist during a countdown cancels it. Before that,
        // the frontmost mindfulness session can continue to observe signals.
        if !active {
            if case .countdown = screen { stop() }
            if screen == .offer { stop() }
        }
    }

    func begin(_ choice: PulseGate.Choice, wrist: WristSession) {
        guard screen == .setup, active, wrist.readyForCheck else { return }
        self.wrist = wrist
        automatic = choice == .automaticTaps
        screen = .preparing
        let run = generation
        #if DEBUG && targetEnvironment(simulator)
        simulated = true
        let history = (0..<24).map { 72.0 + Double($0 % 5) }
        guard let reference = PulseChange.Reference(history) else { stop(); return }
        start(reference, choice: choice, run: run)
        #else
        let sensors = PulseSensors()
        input = sensors
        readings = Task { [weak self] in
            do {
                let reference = try await sensors.prepare()
                try Task.checkCancellation()
                guard self?.generation == run else { return }
                // Give the system authorization sheet time to dismiss.
                for _ in 0..<30 where self?.active != true {
                    try await Task.sleep(for: .milliseconds(100))
                }
                guard self?.start(reference, choice: choice, run: run) == true else { return }
                sensors.observeMotion { [weak self] acceleration, time in
                    guard let self, self.generation == run else { return }
                    guard let acceleration else { self.fail(.motion); return }
                    self.lastMotion = time
                    self.detector?.motion(acceleration, at: time)
                }
                try await sensors.observePulse { [weak self] bpm, measured, received in
                    guard let self, self.generation == run else { return }
                    self.detector?.pulse(bpm, measured: measured, received: received)
                }
            } catch {
                guard self?.generation == run, !Task.isCancelled else { return }
                self?.fail(error as? PulseSensors.Issue ?? .delivery)
            }
        }
        #endif
    }

    @discardableResult
    private func start(_ reference: PulseChange.Reference, choice: PulseGate.Choice, run: UUID) -> Bool {
        guard generation == run else { return false }
        guard active, wrist?.beginQuietPeriod(interrupted: { [weak self] in
            if self?.generation == run { self?.stop(message: "Quiet time ended.") }
        }) == true else {
            stop(message: "Open Cove and try again.")
            return false
        }
        detector = PulseChange(reference: reference)
        gate = PulseGate(choice: choice, started: now)
        secondsLeft = Int(PulseGate.duration)
        status = "Settling in"
        screen = .watching
        timer = Task { [weak self] in
            while !Task.isCancelled && self?.generation == run {
                self?.tick()
                do { try await Task.sleep(for: .milliseconds(200)) } catch { return }
            }
        }
        return true
    }

    private func tick() {
        guard wrist?.readyForCheck == true, var gate else { stop(); return }
        let time = now
        #if DEBUG && targetEnvironment(simulator)
        advanceDemo(elapsed: time - gate.started, now: time)
        #else
        if time - (lastMotion ?? gate.started) > 5 { fail(.motion); return }
        #endif
        guard let detector else { stop(); return }
        let quiet = detector.isQuiet(at: time)
        let matched = detector.freshMatch(at: time)
        let wasCounting = gate.deadline != nil
        let effect = gate.tick(at: time, eligible: wrist?.readyForCheck == true,
                               matched: matched, active: active)
        self.gate = gate
        switch effect {
        case .expired: stop(message: "Time’s up. No exercise started.")
        case .cancelled: stop(message: "Check ended. No exercise started.")
        case .alert:
            WKInterfaceDevice.current().play(.click)
        case .offer:
            if gate.alertedAt == nil { WKInterfaceDevice.current().play(.click) }
            finish()
            screen = .offer
        case .wristTaps:
            if active { wrist?.beginPulseTaps() }
            stop()
        case .none:
            if let deadline = gate.deadline {
                if !wasCounting && gate.alertedAt == nil { WKInterfaceDevice.current().play(.click) }
                let next = Screen.countdown(max(1, Int(ceil(deadline - time))))
                if screen != next { screen = next }
            } else {
                let remaining = Int(ceil(PulseGate.duration - (time - gate.started)))
                if remaining != secondsLeft { secondsLeft = remaining }
                let title = !quiet ? "Settling in" : detector.confirming(at: time)
                    ? "Checking again" : "Wrist still"
                if title != status { status = title }
            }
        }
    }

    private func fail(_ issue: PulseSensors.Issue) {
        switch issue {
        case .history: stop(message: "Need more quiet readings. Check Heart Rate access in Health.")
        case .unavailable: stop(message: "Heart rate or motion unavailable.")
        case .motion: stop(message: "Wrist motion unavailable.")
        case .delivery: stop(message: "Check Health access and try again.")
        }
    }

    private func finish() {
        generation = UUID()
        gate?.cancel()
        gate = nil
        detector = nil
        lastMotion = nil
        timer?.cancel()
        timer = nil
        readings?.cancel()
        readings = nil
        input?.stop()
        input = nil
        wrist?.endQuietPeriod()
        wrist = nil
        #if DEBUG && targetEnvironment(simulator)
        demoStep = 0
        #endif
    }

    func stop(message: String? = nil) {
        finish()
        screen = message.map(Screen.ended) ?? .hidden
        simulated = false
        automatic = false
    }

    #if DEBUG && targetEnvironment(simulator)
    private var demoStep = 0
    /// Accelerate only the invented input. The actual five-second cancellation
    /// window and wrist playback run at normal speed through the live gate.
    private func advanceDemo(elapsed: Double, now: Double) {
        if demoStep == 0 {
            for offset in (0...50).reversed() { detector?.motion(0.04, at: now - Double(offset)) }
            demoStep = 1
        } else {
            detector?.motion(0.04, at: now)
        }
        if elapsed >= 2, demoStep == 1 {
            detector?.pulse(94, measured: now - 15, received: now)
            demoStep = 2
        }
        if elapsed >= 7.2, demoStep == 2 {
            detector?.pulse(97, measured: now, received: now)
            demoStep = 3
        }
    }
    #endif
}
