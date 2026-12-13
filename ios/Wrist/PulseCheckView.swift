import SwiftUI

struct PulseCheckView: View {
    @ObservedObject var monitor: PulseMonitor
    @ObservedObject var wrist: WristSession
    @State private var automatic = false
    private let peach = Color(red: 1, green: 0.82, blue: 0.60)
    private let ink = Color(red: 0.04, green: 0.09, blue: 0.19)

    var body: some View {
        ScrollView {
            VStack(spacing: 6) {
                #if DEBUG && targetEnvironment(simulator)
                Text("Simulated readings")
                    .font(.caption.weight(.medium)).foregroundStyle(peach)
                #endif
                switch monitor.screen {
                case .setup:
                    heading("Pulse check")
                    Text("Sit somewhere safe for up to 15 minutes. Keep Cove open.").font(.footnote)
                    Text("Cove looks for two pulse readings above or below your quiet range while your wrist is still. Ordinary changes can trigger it.")
                        .font(.footnote)
                    #if DEBUG && targetEnvironment(simulator)
                    Text("Demo uses invented data and skips ahead.").font(.footnote).foregroundStyle(peach)
                    #else
                    Text("Uses heart rate and motion on this Watch. Nothing is saved or sent. Readings may be too infrequent.")
                        .font(.footnote).foregroundStyle(peach)
                    #endif
                    Toggle("Auto-start taps", isOn: $automatic)
                        .font(.headline).tint(peach).frame(minHeight: 44)
                    Text(automatic
                         ? "After one alert tap and a 5-second countdown, start 30 seconds of wrist taps. Cancel anytime."
                         : "One tap alerts you to a private check-in. You choose whether to start.")
                        .font(.footnote)
                    let shownChoice = automatic
                    let setup = monitor.generation
                    action(shownChoice ? "Enable once" : "Begin check", primary: true) {
                        guard automatic == shownChoice, setup == monitor.generation else { return }
                        monitor.begin(shownChoice ? .automaticTaps : .ask, wrist: wrist)
                    }
                    cancel
                case .preparing:
                    heading("Preparing")
                    Text("Checking for recent quiet readings.").font(.footnote)
                    cancel
                case .watching:
                    Image(systemName: "waveform.path.ecg").font(.title2).foregroundStyle(peach)
                        .accessibilityHidden(true)
                    heading(monitor.status)
                    Text(monitor.automatic ? "Auto-start taps" : "Ask first").font(.footnote)
                    if !monitor.simulated {
                        Text(String(format: "%d:%02d left", monitor.secondsLeft / 60, monitor.secondsLeft % 60))
                            .monospacedDigit().font(.footnote).foregroundStyle(peach)
                    }
                    cancel
                case .countdown(let remaining):
                    heading("Pulse changed")
                    Text("Taps in \(remaining)s")
                        .font(.system(.title2, design: .rounded, weight: .semibold))
                        .monospacedDigit().foregroundStyle(peach)
                    action("Cancel", primary: true) { monitor.stop() }
                case .ended(let reason):
                    Text(reason).font(.headline)
                    action("Done", primary: true) { monitor.stop() }
                case .hidden, .offer:
                    EmptyView()
                }
            }
            .padding(.horizontal, 4)
            .padding(.bottom, 6)
            .frame(maxWidth: .infinity)
        }
        .multilineTextAlignment(.center)
        .background(LinearGradient(colors: [ink, Color(red: 0.15, green: 0.26, blue: 0.41), ink],
                                   startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .privacySensitive()
    }

    private var cancel: some View { action("Cancel") { monitor.stop() } }

    private func heading(_ text: String) -> some View {
        Text(text).font(.system(.headline, design: .serif)).accessibilityAddTraits(.isHeader)
    }

    private func action(_ text: String, primary: Bool = false, perform: @escaping () -> Void) -> some View {
        Button(action: perform) {
            Text(text).font(.body.weight(.medium))
                .frame(maxWidth: .infinity, minHeight: 44)
                .foregroundStyle(primary ? ink : .white)
                .background(primary ? peach : Color.white.opacity(0.14), in: Capsule())
                .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
    }
}
