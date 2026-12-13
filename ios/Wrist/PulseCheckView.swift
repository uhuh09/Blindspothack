import SwiftUI

struct PulseCheckView: View {
    @ObservedObject var monitor: PulseMonitor
    @ObservedObject var wrist: WristSession
    @Environment(\.scenePhase) private var phase
    private let peach = Color(red: 1, green: 0.82, blue: 0.60)

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                #if DEBUG && targetEnvironment(simulator)
                Text("Simulated readings").font(.footnote).foregroundStyle(peach)
                #endif
                let run = monitor.generation
                switch monitor.screen {
                case .setup:
                    heading("Pulse check")
                    Text("Compare your pulse at rest or on a steady walk. No alerts or automatic taps.").font(.footnote)
                    action("Begin check") { monitor.begin(wrist: wrist, setup: run) }
                    cancel
                    Text("Keep Cove open. Review before 15 minutes or the check clears. Stop somewhere safe to look.").font(.footnote)
                    Text("Uses heart rate, walking averages and motion on this Watch. Readings stay in memory. This can’t tell if you’re dissociating.").font(.footnote)
                case .preparing:
                    heading("Preparing")
                    Text("Looking for recent readings.").font(.footnote)
                    cancel
                case .watching:
                    heading(title)
                    Text(String(format: "%d:%02d left", monitor.secondsLeft / 60, monitor.secondsLeft % 60))
                        .font(.footnote).monospacedDigit().foregroundStyle(peach)
                    action("Start taps") { manual(run) }
                    action("Review & end") { monitor.review(run) }
                    cancel
                case let .review(outcome):
                    heading("This check")
                    Text("At rest").font(.footnote).foregroundStyle(peach)
                    Text(result(outcome.still)).font(.body)
                    Text("Walking").font(.footnote).foregroundStyle(peach)
                    Text(result(outcome.walking)).font(.body)
                    Text("Pulse changes have many causes. This can’t tell if you’re dissociating. Results clear in a minute.")
                        .font(.footnote)
                    action("Done") { monitor.stop() }
                    action("Start taps") { manual(run) }
                case .ended(let message):
                    Text(message).font(.headline)
                    action("Done") { monitor.stop() }
                    action("Start taps") { manual(run) }
                case .hidden:
                    EmptyView()
                }
            }
            .padding(.horizontal, 4).padding(.bottom, 6).frame(maxWidth: .infinity)
        }
        .id(page)
        .multilineTextAlignment(.center)
        .background(Color(red: 0.05, green: 0.12, blue: 0.24).ignoresSafeArea())
        .privacySensitive()
    }

    private var page: Int {
        switch monitor.screen {
        case .hidden: 0
        case .setup: 1
        case .preparing: 2
        case .watching: 3
        case .review: 4
        case .ended: 5
        }
    }

    private var title: String {
        switch monitor.status {
        case .waiting: "Waiting for motion data"
        case .settling: "Settling in"
        case .recovery: "Resting after movement"
        case .missingHistory(.still): "Need resting history"
        case .missingHistory(.walking): "Need walking history"
        case .observing(.still): "At rest"
        case .observing(.walking): "Steady walk"
        }
    }

    private func result(_ finding: PulseCheck.Finding) -> String {
        switch finding {
        case .insufficient: "Not enough readings"
        case .compared: "No repeated shift"
        case .higher: "Two higher readings"
        case .lower: "Two lower readings"
        case .both: "Shifts both ways"
        }
    }

    private func manual(_ run: UUID) {
        guard run == monitor.generation, phase == .active, wrist.readyForCheck else { return }
        monitor.stop()
        wrist.solo()
    }

    private var cancel: some View { action("Cancel") { monitor.stop() } }
    private func heading(_ text: String) -> some View {
        Text(text).font(.system(.headline, design: .serif)).accessibilityAddTraits(.isHeader)
    }

    private func action(_ text: String, perform: @escaping () -> Void) -> some View {
        Button(text, action: perform).frame(minHeight: 44)
    }
}

/// The wearer explicitly schedules this exercise. The timer has no sensor inputs.
struct TimedTapsView: View {
    @ObservedObject var wrist: WristSession
    let close: () -> Void
    @Environment(\.scenePhase) private var phase
    @State private var timer: WristTapTimer?
    @State private var remaining = 0
    @State private var token = UUID()
    @State private var origin = ContinuousClock.now

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                if timer != nil {
                    Text("Wrist taps in").font(.headline)
                    Text("\(remaining)s").font(.largeTitle.monospacedDigit())
                    Button("Cancel") { cancel() }.tint(.orange)
                    Button("Start now") { if phase == .active { start() } }
                } else {
                    Text("Tap timer").font(.headline)
                    Text("Sit somewhere safe. Schedule 30 seconds of taps on this Watch. Keep Cove open. Taps may start with your wrist down.")
                        .font(.footnote)
                    let setup = token
                    Button("Start in 30s") { schedule(.short, setup) }
                    Button("Start in 1 min") { schedule(.minute, setup) }
                    Button("Cancel") { cancel() }
                }
            }.multilineTextAlignment(.center)
        }
        .id(timer != nil)
        .task(id: token) {
            let run = token
            while timer != nil && run == token && !Task.isCancelled {
                let d = origin.duration(to: .now).components
                let time = Double(d.seconds) + Double(d.attoseconds) / 1e18
                let effect = timer?.tick(at: time, frontmost: phase != .background, idle: wrist.readyForCheck)
                switch effect {
                case .waiting(let value): remaining = value
                case .start: start(); return
                case .cancelled: cancel(); return
                default: return
                }
                do { try await Task.sleep(for: .milliseconds(150)) } catch { return }
            }
        }
        .onChange(of: phase) { _, value in if value == .background { cancel() } }
        .onDisappear { clear() }
    }

    private func schedule(_ delay: WristTapTimer.Delay, _ setup: UUID) {
        guard setup == token, timer == nil, phase == .active, wrist.readyForCheck else { return }
        let run = UUID()
        guard wrist.beginQuietPeriod(interrupted: {
            if token == run { cancel() }
        }) else { cancel(); return }
        origin = .now
        remaining = delay.rawValue
        timer = WristTapTimer(delay, now: 0)
        token = run
    }

    private func start() {
        guard phase != .background, timer != nil, wrist.readyForCheck else { cancel(); return }
        wrist.solo()
        cancel()
    }

    private func clear() {
        token = UUID()
        timer?.cancel()
        timer = nil
        wrist.endQuietPeriod()
    }

    private func cancel() { clear(); close() }
}
