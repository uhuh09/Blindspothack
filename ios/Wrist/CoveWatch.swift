import SwiftUI
import ImageIO

@main
struct CoveWatch: App {
    @StateObject private var wrist = WristSession()
    @Environment(\.scenePhase) private var phase
    var body: some Scene {
        WindowGroup {
            WatchCheckInHost(wrist: wrist)
                .onChange(of:phase,initial:true) { _,phase in wrist.focus(phase) }
                #if DEBUG && targetEnvironment(simulator)
                .task {
                    if ProcessInfo.processInfo.arguments.contains("-CoveWatchStart") {
                        let filming = ProcessInfo.processInfo.arguments.contains("-CoveRecord")
                        try? await Task.sleep(for:.seconds(filming ? 8 : 3))
                        wrist.command(.start)
                    }
                }
                #endif
        }
    }
}

/// Keep the action in one place, including when the phone starts a session.
struct WristFace: View {
    @ObservedObject var wrist: WristSession
    let openCheckIn: (() -> Void)?
    let openPulse: (() -> Void)?
    @State private var menu = false
    @Environment(\.scenePhase) private var phase
    // The Watch shares the phone artwork. Decode it once at wrist scale.
    private static let lake: Image = {
        guard let url = Bundle.main.url(forResource: "Lake", withExtension: "png"),
              let file = CGImageSourceCreateWithURL(url as CFURL, nil),
              let frame = CGImageSourceCreateThumbnailAtIndex(file, 0, [
                kCGImageSourceCreateThumbnailFromImageAlways: true,
                kCGImageSourceThumbnailMaxPixelSize: 1120
              ] as CFDictionary) else { return Image(systemName: "sun.horizon") }
        return Image(decorative: frame, scale: 2)
    }()
    private let cream = Color(red: 1, green: 0.973, blue: 0.916)
    private let peach = Color(red: 1, green: 0.835, blue: 0.64)
    private let ink = Color(red: 0.05, green: 0.12, blue: 0.24)

    var body: some View {
        ZStack {
            if menu {
                options
            } else {
                GeometryReader { geo in
                    let size = geo.size
                    let diameter = min(size.width * 0.61, size.height * 0.51)
                    ZStack {
                        Self.lake.resizable().scaledToFill()
                            .frame(width: size.width, height: size.height).clipped()
                            .overlay(LinearGradient(colors: [ink.opacity(0.22), .clear, ink.opacity(0.56)],
                                                    startPoint: .top, endPoint: .bottom))
                            .accessibilityHidden(true)
                        Button { menu = true } label: {
                            HStack(spacing: 7) {
                                Image(systemName: "line.3.horizontal")
                                    .font(.system(size: 15, weight: .medium))
                                Text(wordmark).font(.system(size: 18, weight: .medium, design: .serif))
                                    .minimumScaleFactor(0.8).lineLimit(1)
                            }
                            .frame(width: size.width * 0.46, height: 44).contentShape(Rectangle())
                        }
                        .accessibilityLabel("Menu")
                        .position(x: size.width * 0.31, y: max(22, size.height * 0.135))
                        primary(diameter)
                            .position(x: size.width / 2, y: size.height * 0.52)
                        if wrist.inSession && !wrist.running {
                            Button("Resume", action: wrist.control(.resume))
                                .font(.system(size: 16, weight: .semibold))
                                .frame(width: size.width * 0.68, height: 44)
                                .contentShape(Rectangle()).disabled(wrist.busy)
                                .position(x: size.width / 2, y: size.height * 0.875)
                        } else {
                            Text(subtitle).font(.system(size: 15, weight: .medium))
                                .monospacedDigit().lineLimit(1).minimumScaleFactor(0.78)
                                .frame(width: size.width * 0.86)
                                .position(x: size.width / 2, y: size.height * 0.87)
                        }
                    }.buttonStyle(.plain)
                }.ignoresSafeArea()
            }
        }
        .foregroundStyle(cream)
        .onChange(of: wrist.inSession) { _, _ in menu = false }
        .onChange(of: phase) { _, value in if value == .background { menu = false } }
    }

    private var wordmark: String {
        #if DEBUG && targetEnvironment(simulator)
        if wrist.demoTaps { return "Demo" }
        #endif
        return "Cove"
    }

    private var subtitle: String {
        if !wrist.alert.isEmpty { return wrist.alert }
        if wrist.inSession { return wrist.hint }
        if wrist.busy { return wrist.idleTitle }
        if wrist.retryRevision != nil { return "Check iPhone" }
        return wrist.idleChoice == .paired ? "With iPhone" : "Wrist only · 30s"
    }

    @ViewBuilder private func primary(_ diameter: CGFloat) -> some View {
        if wrist.inSession {
            Button(action: wrist.control(.stop)) {
                disc(diameter, title: nil)
            }
            .accessibilityLabel("End")
            .accessibilityValue(status)
            .accessibilityHint("Stop this exercise")
        } else if let revision = wrist.retryRevision {
            Button { wrist.retryEnd(revision) } label: {
                disc(diameter, title: "Retry End")
            }.accessibilityLabel("Retry End")
        } else {
            // Capture the displayed choice. A reconnection must never turn a
            // wrist-only press into a request to play audio on the phone.
            let choice = wrist.idleChoice
            Button { wrist.start(choice) } label: {
                disc(diameter, title: "Start")
            }
            .accessibilityLabel(choice == .paired ? "Start both" : "Start wrist only")
            .disabled(wrist.busy)
        }
    }

    private func disc(_ diameter: CGFloat, title: String?) -> some View {
        ZStack {
            Circle().fill(LinearGradient(colors: [cream, peach], startPoint: .topLeading, endPoint: .bottomTrailing))
                .overlay(Circle().stroke(cream, lineWidth: 1))
                .shadow(color: peach.opacity(0.48), radius: diameter * 0.16)
            if let title {
                Text(title).font(.system(size: diameter * 0.21, weight: .semibold))
                    .lineLimit(1).minimumScaleFactor(0.72).padding(7)
            } else {
                Circle().trim(from: 0, to: wrist.elapsed / wrist.state.plan.length)
                    .stroke(ink.opacity(0.75), style: StrokeStyle(lineWidth: 3, lineCap: .round))
                    .rotationEffect(.degrees(-90)).padding(6)
                Image(systemName: "stop.fill").font(.system(size: diameter * 0.24))
            }
        }
        .frame(width: diameter, height: diameter)
        .contentShape(Circle()).foregroundStyle(ink)
    }

    private var status: String {
        let mode = wrist.local ? "Wrist" : wrist.online ? "iPhone" : "Offline"
        let s = max(0, Int(ceil(wrist.state.plan.length - wrist.elapsed)))
        return mode + " · " + String(format: "%d:%02d", s / 60, s % 60)
    }

    private var options: some View {
        ScrollView {
            VStack(spacing: 5) {
                Button("Done") { menu = false }
                    .font(.headline).foregroundStyle(peach)
                if wrist.inSession {
                    Text(status).monospacedDigit().font(.footnote)
                    option("End", "stop.fill", wrist.control(.stop))
                    let running = wrist.running
                    option(running ? "Pause" : "Resume", running ? "pause.fill" : "play.fill",
                           wrist.control(running ? .pause : .resume)).disabled(wrist.busy)
                    HStack {
                        smallControl("Repeat", "arrow.counterclockwise", .repeatStep)
                        smallControl("Next", "forward.end.fill", .next)
                    }.disabled(wrist.busy)
                } else {
                    if let openCheckIn { option("Check in", "sun.horizon", openCheckIn) }
                    if let openPulse { option("Pulse check", "waveform.path.ecg", openPulse) }
                    if wrist.idleChoice == .paired {
                        option("Wrist only", "applewatch", wrist.solo).disabled(wrist.busy)
                    }
                    if !wrist.alert.isEmpty { Text(wrist.alert).font(.footnote) }
                }
            }
        }.background(ink.ignoresSafeArea())
    }

    private func option(_ title: String, _ symbol: String, _ perform: @escaping () -> Void) -> some View {
        Button {
            menu = false
            perform()
        } label: {
            Label(title, systemImage: symbol).frame(minHeight: 34)
        }.accessibilityLabel(title)
    }

    private func smallControl(_ title: String, _ symbol: String, _ request: Request) -> some View {
        let action = wrist.control(request)
        return Button {
            menu = false
            action()
        } label: {
            Image(systemName: symbol).frame(minHeight: 34)
        }.accessibilityLabel(title)
    }
}
