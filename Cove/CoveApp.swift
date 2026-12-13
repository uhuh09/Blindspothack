import SwiftUI
import AVFAudio
import AppIntents

@main
struct CoveApp: App {
    @StateObject private var session = Session.shared
    @Environment(\.scenePhase) private var phase
    var body: some Scene {
        WindowGroup {
            Shore(session: session)
                .preferredColorScheme(.dark)
                .onChange(of: phase) { _, value in
                    if value != .active { session.interrupt() }
                }
                .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.interruptionNotification)
                    .receive(on: RunLoop.main)) { event in
                        if event.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt == AVAudioSession.InterruptionType.began.rawValue {
                            session.interrupt()
                        }
                    }
                .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.mediaServicesWereResetNotification)
                    .receive(on: RunLoop.main)) { _ in session.outputChanged() }
                .onReceive(NotificationCenter.default.publisher(for: AVAudioSession.routeChangeNotification)
                    .receive(on: RunLoop.main)) { event in
                        let raw = event.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt ?? 0
                        let old = event.userInfo?[AVAudioSessionRouteChangePreviousRouteKey] as? AVAudioSessionRouteDescription
                        let oldID = old?.outputs.map(\.uid).joined(separator: "|")
                        if raw == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue ||
                            (oldID != nil && oldID != session.sound.routeID) ||
                            (session.voice && !session.sound.canSpeak) {
                            session.outputChanged()
                        }
                    }
        }
    }
}

struct BeginCove: AppIntent {
    static let title: LocalizedStringResource = "Start a Cove session"
    static let description = IntentDescription("Open Cove and begin your saved grounding exercise.")
    static let openAppWhenRun = true
    @MainActor func perform() async throws -> some IntentResult {
        Session.shared.start()
        return .result()
    }
}
struct Shortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent: BeginCove(), phrases: ["Start a session in \(.applicationName)"],
                    shortTitle: "Start a session", systemImageName: "sun.horizon")
    }
}
