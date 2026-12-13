import AppIntents
import Foundation

/// Only the phone app registers this dependency. Widgets never load settings or own a player.
struct CoveStartAction: Sendable {
    let run: @MainActor @Sendable () throws -> Void
}

/// Keep the original, parameterless shortcut identity for existing Shortcuts users.
struct BeginCove: AppIntent {
    static let title: LocalizedStringResource = "Start a Cove session"
    static let description = IntentDescription("Open Cove and begin your saved grounding exercise.")
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresLocalDeviceAuthentication
    static let openAppWhenRun = true
    @available(iOS 26.0, *)
    static var supportedModes: IntentModes { .foreground(.immediate) }
    @available(iOS 27.0, *)
    static var allowedExecutionTargets: IntentExecutionTargets { .main }

    @AppDependency private var start: CoveStartAction

    init() { self.init(manager: .shared) }

    init(manager: AppDependencyManager) {
        // Fail closed if called without the app, rather than saving a start for a future launch.
        _start = AppDependency(manager: manager, default: CoveStartAction { throw CocoaError(.featureUnsupported) })
    }

    @MainActor func perform() async throws -> IntentResultContainer<Never, Never, Never, Never> {
        try start.run()
        return .result()
    }
}

/// A Control needs an OpenIntent to bring the containing app to the front.
@available(iOS 18.0, *)
struct OpenCoveSession: OpenIntent {
    enum Destination: String, AppEnum {
        case session
        static let typeDisplayRepresentation: TypeDisplayRepresentation = "Cove"
        static let caseDisplayRepresentations: [Destination: DisplayRepresentation] = [.session: "Session"]
    }

    static let title: LocalizedStringResource = "Start Cove"
    static let isDiscoverable = false
    static let authenticationPolicy: IntentAuthenticationPolicy = .requiresLocalDeviceAuthentication
    @available(iOS 27.0, *)
    static var allowedExecutionTargets: IntentExecutionTargets { .main }

    @Parameter(title: "Destination", default: .session) var target: Destination

    @MainActor func perform() async throws -> some IntentResult {
        // Invoke through App Intents so the phone dependency is resolved before perform().
        let begin = BeginCove()
        try await begin(donate: false) as Void
        return .result()
    }
}
