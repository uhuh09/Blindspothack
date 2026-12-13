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
        let start = CoveStartAction(session: Session.shared)
        AppDependencyManager.shared.add(dependency: start)
        let audio = CoveAudioAction(session: Session.shared)
        AppDependencyManager.shared.add(dependency: audio)
        let stop = CoveStopAction(session: Session.shared)
        AppDependencyManager.shared.add(dependency: stop)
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

extension CoveStartAction {
    @MainActor init(session: Session) {
        // start() already ignores both playing and paused sessions. Never toggle here.
        self.init { session.start() }
    }
}

extension CoveAudioAction {
    @MainActor init(session: Session) {
        self.init { session.playAudioFromControl() }
    }
}

extension CoveStopAction {
    @MainActor init(session: Session) {
        self.init {
            if session.active { session.home() }
            else { session.cancelPreview() }
        }
    }
}

struct PlayCove: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Play Cove chimes"
    static let description = IntentDescription("Play your saved sound session without opening Cove. Can play through speakers. Silent mode stays quiet.")
    @MainActor func perform() async throws -> some IntentResult & ProvidesDialog {
        let session = Session.shared
        guard !session.options.mode.muted else {
            return .result(dialog:"Audio is off. Start a Cove session to use text prompts.")
        }
        session.playAudioFromControl()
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
