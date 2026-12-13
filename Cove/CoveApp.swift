import UserNotifications
import SwiftUI
import AppIntents

@main
struct CoveApp: App {
    @StateObject private var session = Session.shared
    @Environment(\.scenePhase) private var phase
    // Initialize connectivity even when watchOS wakes the phone in the background.
    init() {
        UNUserNotificationCenter.current().delegate = PromptDelegate.shared
        _ = Session.shared
    }

    var body: some Scene {
        WindowGroup {
            Shore(session: session)
                .preferredColorScheme(.dark)
                .onChange(of:phase,initial:true) { _,value in session.sceneChanged(value) }
                #if DEBUG && targetEnvironment(simulator)
                .task {
                    if ProcessInfo.processInfo.arguments.contains("-CoveRehearsal") {
                        try? await Task.sleep(for:.seconds(2))
                        session.start()
                    }
                }
                #endif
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

struct PlayCove: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Play Cove chimes"
    static let description = IntentDescription("Play your saved sound session without opening Cove. Can play through speakers. Silent mode stays quiet.")
    @MainActor func perform() async throws -> some IntentResult & ProvidesDialog {
        let session = Session.shared
        guard session.options.mode != .silent else {
            return .result(dialog:"Silent mode is on. Start a Cove session to use text prompts.")
        }
        if session.phase == .paused && !session.silent { session.toggle() }
        else if !session.active { session.start() }
        if session.phase != .playing || session.silent { return .result(dialog:"Open Cove to check your session.") }
        return .result(dialog:"Playing Cove.")
    }
}

struct EndCove: AppIntent {
    static let title: LocalizedStringResource = "End Cove session"
    @MainActor func perform() async throws -> some IntentResult {
        if Session.shared.active { Session.shared.home() }
        return .result()
    }
}

struct Shortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(intent:BeginCove(), phrases:["Start a session in \(.applicationName)"],
                    shortTitle:"Start a session",systemImageName:"sun.horizon")
        AppShortcut(intent:PlayCove(), phrases:["Play \(.applicationName) chimes"],
                    shortTitle:"Play chimes",systemImageName:"waveform")
        AppShortcut(intent:EndCove(), phrases:["End my \(.applicationName) session"],
                    shortTitle:"End session",systemImageName:"stop.circle")
    }
}
