import AppIntents
import XCTest
@testable import Cove

final class StartIntentTests: XCTestCase {
    @MainActor func testWidgetStartsConfiguredSessionOnceAndNeverResumes() async throws {
        for mode in [OutputMode.silent, .taps, .centered, .spatial] {
            let session = Session(persist: false)
            defer { session.home() }
            session.options = Preferences(duration: 30, mode: mode, anchor: .color, volume: 0)
            session.sceneChanged(.active)
            let manager = AppDependencyManager()
            let action = CoveStartAction(session: session)
            manager.add(dependency: action)
            let intent = BeginCove(manager: manager)

            try await intent(donate: false) as Void
            XCTAssertEqual(session.phase, .playing)
            XCTAssertEqual(session.options.mode, mode)
            XCTAssertEqual(session.stepLength, 10)
            XCTAssertEqual(session.options.anchor, .color)
            XCTAssertFalse(session.voice)
            XCTAssertEqual(session.sound.playhead == nil, mode.muted)

            // A second tap must not rewind playback or toggle it off.
            session.play(1)
            let current = session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
            try await intent(donate: false) as Void
            XCTAssertEqual(session.phase, .playing)
            XCTAssertEqual(session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970).revision, current.revision)

            session.interrupt()
            let position = session.position
            try await intent(donate: false) as Void
            XCTAssertEqual(session.phase, .paused)
            XCTAssertEqual(session.position, position)
            XCTAssertNil(session.sound.playhead)
        }
    }

    @MainActor func testMissingPhoneActionCannotStartPlayback() async {
        let intent = BeginCove(manager: AppDependencyManager())
        do {
            try await intent(donate: false) as Void
            XCTFail("A widget process without the phone action must reject Start.")
        } catch {
            XCTAssertEqual((error as? CocoaError)?.code, .featureUnsupported)
        }
    }

    func testEntryPointsRequireUnlockedPhoneAndForeground() {
        XCTAssertTrue(BeginCove.openAppWhenRun)
        XCTAssertEqual(BeginCove.authenticationPolicy, .requiresLocalDeviceAuthentication)
        if #available(iOS 18, *) {
            XCTAssertEqual(OpenCoveSession().target, .session)
            XCTAssertEqual(OpenCoveSession.authenticationPolicy, .requiresLocalDeviceAuthentication)
        }
        if #available(iOS 26, *) {
            XCTAssertEqual(BeginCove.supportedModes, .foreground(.immediate))
            XCTAssertEqual(OpenCoveSession.supportedModes, .foreground(.immediate))
        }
        if #available(iOS 27, *) {
            XCTAssertEqual(BeginCove.allowedExecutionTargets, .main)
            XCTAssertEqual(OpenCoveSession.allowedExecutionTargets, .main)
        }
    }
}
