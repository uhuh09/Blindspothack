import AppIntents
import Foundation

/// The phone owns the player. The extension has no settings, player or pending request.
struct CoveAudioAction: Sendable {
    let play: @MainActor @Sendable () throws -> Void
}

/// A separate, opt-in audio control. Opening the app still requires authentication.
struct PlayCoveAudio: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Play Cove"
    static let isDiscoverable = false
    static let authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed
    static let openAppWhenRun = false
    @available(iOS 26.0, *)
    static var supportedModes: IntentModes { .background }
    @available(iOS 27.0, *)
    static var allowedExecutionTargets: IntentExecutionTargets { .main }

    @AppDependency private var action: CoveAudioAction

    init() { self.init(manager: .shared) }

    init(manager: AppDependencyManager) {
        _action = AppDependency(manager: manager, default: CoveAudioAction { throw CocoaError(.featureUnsupported) })
    }

    @MainActor func perform() async throws -> IntentResultContainer<Never, Never, Never, Never> {
        try Task.checkCancellation()
        try action.play()
        return .result()
    }
}

/// A separate control keeps a repeated Stop from ever becoming a fresh Play.
struct CoveStopAction: Sendable {
    let stop: @MainActor @Sendable () throws -> Void
}

struct StopCoveAudio: AudioPlaybackIntent {
    static let title: LocalizedStringResource = "Stop Cove"
    static let isDiscoverable = false
    static let authenticationPolicy: IntentAuthenticationPolicy = .alwaysAllowed
    static let openAppWhenRun = false
    @available(iOS 26.0, *)
    static var supportedModes: IntentModes { .background }
    @available(iOS 27.0, *)
    static var allowedExecutionTargets: IntentExecutionTargets { .main }

    @AppDependency private var action: CoveStopAction

    init() { self.init(manager: .shared) }

    init(manager: AppDependencyManager) {
        _action = AppDependency(manager: manager, default: CoveStopAction { throw CocoaError(.featureUnsupported) })
    }

    @MainActor func perform() async throws -> IntentResultContainer<Never, Never, Never, Never> {
        try action.stop()
        return .result()
    }
}
