import SwiftUI

/// Playback, including a remote session or an unconfirmed End, always owns the screen first.
struct WatchCheckInHost: View {
    @ObservedObject var wrist: WristSession
    @Environment(\.scenePhase) private var phase
    @StateObject private var monitor = PulseMonitor()
    @State private var fromPulse = false
    @State private var checkIn = WristCheckIn()
    #if DEBUG && targetEnvironment(simulator)
    @State private var triedDemo = false
    @State private var isDemo = false
    #endif

    private var idle: Bool {
        wrist.readyForCheck
    }

    private var available: Bool { idle && phase == .active }

    var body: some View {
        ZStack {
            if monitor.screen != .hidden && idle {
                PulseCheckView(monitor: monitor, wrist: wrist)
                    .id(monitor.screen == .setup)
            } else if let card = checkIn.card, available {
                WatchCheckInView(card: card, demo: demo, fromPulse: fromPulse,
                                 pulse: openPulseCheck) { action in
                    respond(action, from: card)
                }
                .id(card.id)
                .task {
                    do { try await Task.sleep(until: card.deadline, clock: .continuous) }
                    catch { return }
                    respond(.close, from: card)
                }
            } else {
                WristFace(wrist: wrist, openCheckIn: idle ? openManually : nil,
                          openPulse: idle ? openPulseCheck : nil)
            }
        }
        .onChange(of: phase, initial: true) { _, value in
            monitor.focus(value, idle: idle)
        }
        .onChange(of: idle) { _, value in
            monitor.focus(phase, idle: value)
        }
        .onChange(of: monitor.screen) { _, value in
            guard value == .offer else { return }
            #if DEBUG && targetEnvironment(simulator)
            isDemo = monitor.simulated
            #endif
            monitor.stop()
            fromPulse = true
            checkIn.open(available: available)
        }
        .onChange(of: available, initial: true) { _, ready in
            if !ready { checkIn.clear() }
            #if DEBUG && targetEnvironment(simulator)
            if ready && !triedDemo {
                triedDemo = true
                let args = ProcessInfo.processInfo.arguments
                if let i = args.firstIndex(of: "-CovePulseDemo"), i + 1 < args.count {
                    let mode = args[i + 1]
                    monitor.focus(phase, idle: idle)
                    monitor.show()
                    if mode == "auto" || mode == "ask" {
                        Task { @MainActor in
                            // Defer until the scene has delivered its initial focus to WristSession.
                            await Task.yield()
                            monitor.begin(mode == "auto" ? .automaticTaps : .ask, wrist: wrist)
                        }
                    }
                } else if let i = args.firstIndex(of: "-CoveCheckInReplay"), i + 1 < args.count,
                   case .ask = WristSignalReplay.watchDemo(args[i + 1]) {
                    isDemo = true
                    checkIn.open(available: available)
                }
            }
            #endif
        }
        .onDisappear { checkIn.clear(); monitor.stop() }
    }

    private var demo: Bool {
        #if DEBUG && targetEnvironment(simulator)
        return isDemo
        #else
        return false
        #endif
    }

    private func openPulseCheck() {
        guard available, monitor.screen == .hidden else { return }
        checkIn.clear()
        monitor.show()
    }

    private func openManually() {
        guard checkIn.card == nil, monitor.screen == .hidden else { return }
        fromPulse = false
        #if DEBUG && targetEnvironment(simulator)
        isDemo = false
        #endif
        checkIn.open(available: available)
    }

    private func respond(_ action: WristCheckIn.Action, from card: WristCheckIn.Card) {
        if checkIn.respond(action, from: card, available: available) == .startWristTaps {
            wrist.solo()
        }
    }
}

private struct WatchCheckInView: View {
    let card: WristCheckIn.Card
    let demo: Bool
    let fromPulse: Bool
    let pulse: () -> Void
    let respond: (WristCheckIn.Action) -> Void
    @State private var canStart = false

    private let peach = Color(red: 1, green: 0.82, blue: 0.60)
    private let ink = Color(red: 0.04, green: 0.09, blue: 0.19)

    var body: some View {
        ScrollView {
            VStack(spacing: 5) {
                if demo {
                    Text("Demo · Fictional").font(.footnote).foregroundStyle(peach)
                }
                switch card.step {
                case .question:
                    if fromPulse { Text("Pulse changed").foregroundStyle(peach).font(.footnote) }
                    question("Feeling detached or unreal?")
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 5) {
                            choice("Yes", action: .yes)
                            choice("Unsure", action: .unsure)
                        }.fixedSize(horizontal: true, vertical: false)
                        VStack(spacing: 5) {
                            choice("Yes", action: .yes)
                            choice("Unsure", action: .unsure)
                        }
                    }
                    choice("No / Skip", action: .close)
                    if !demo && !fromPulse {
                        Button(action: pulse) {
                            Label("Pulse check", systemImage: "waveform.path.ecg")
                                .font(.footnote).frame(minHeight: 44).foregroundStyle(peach)
                        }.buttonStyle(.plain)
                    }
                case .offer:
                    question("30 seconds of wrist taps?")
                    choice("Start taps", action: .startTaps, primary: true)
                        .disabled(!canStart)
                        .task {
                            do { try await Task.sleep(until: card.startEnabled, clock: .continuous) }
                            catch { return }
                            canStart = true
                        }
                    choice("Not now", action: .close)
                }
            }
            .padding(.horizontal, 3)
            .padding(.bottom, 4)
        }
        .background(LinearGradient(colors: [ink, Color(red: 0.15, green: 0.26, blue: 0.41), ink],
                                   startPoint: .top, endPoint: .bottom).ignoresSafeArea())
        .multilineTextAlignment(.center)
        .privacySensitive()
    }

    private func question(_ title: String) -> some View {
        Text(title).font(.headline).fixedSize(horizontal: false, vertical: true)
            .accessibilityAddTraits(.isHeader)
    }

    private func choice(_ title: String, action: WristCheckIn.Action, primary: Bool = false) -> some View {
        Button { respond(action) } label: {
            Text(title).font(.body.weight(.medium)).padding(.horizontal, 10)
                .frame(minWidth: 58, maxWidth: .infinity, minHeight: 44)
                .foregroundStyle(primary ? ink : Color.white)
                .background(primary ? peach : Color.white.opacity(0.14), in: Capsule())
                .contentShape(Rectangle())
        }.buttonStyle(.plain)
    }
}
