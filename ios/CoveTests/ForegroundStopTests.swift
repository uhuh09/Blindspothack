import XCTest
@testable import Cove

final class ForegroundStopTests: XCTestCase {
    @MainActor func testOldLandingStopEndsPausedExerciseWithoutResuming() {
        let session = exercise()
        let stop = session.landingAction(for: session.primaryAction)
        session.pause()

        stop()

        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(session.position, 0)
    }

    @MainActor func testOldLandingStopPreservesCompletionAndFeedback() throws {
        let session = exercise()
        let stop = session.landingAction(for: session.primaryAction)
        session.finish()
        let outcome = try XCTUnwrap(session.outcomeRevision)
        session.reflect("Helpful", for: outcome)

        stop()

        XCTAssertEqual(session.phase, .complete)
        XCTAssertEqual(session.outcomeRevision, outcome)
        XCTAssertEqual(session.feedback, "Helpful")
    }

    @MainActor func testOldPanelStopPreservesFeedbackAndLeavesPanelOpen() throws {
        let session = exercise()
        var dismissals = 0
        let stop = try XCTUnwrap(session.panelStop { dismissals += 1 })
        session.finish()
        let outcome = try XCTUnwrap(session.outcomeRevision)
        session.reflect("No change", for: outcome)
        session.present(.menu)

        stop()

        XCTAssertEqual(session.phase, .complete)
        XCTAssertEqual(session.feedback, "No change")
        XCTAssertEqual(dismissals, 0)
        XCTAssertEqual(session.sheet, .menu)
    }

    @MainActor func testOldLandingStopLeavesReplacementPlaying() {
        let session = exercise()
        defer { session.home() }
        let stop = session.landingAction(for: session.primaryAction)
        session.finish()
        session.landingAction(for: session.primaryAction)()
        let replacement = snapshot(session)

        stop()

        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(snapshot(session).sessionRevision, replacement.sessionRevision)
    }

    @MainActor func testOldPanelStopLeavesReplacementAndItsMenuAlone() throws {
        let session = exercise()
        defer { session.home() }
        var dismissals = 0
        let stop = try XCTUnwrap(session.panelStop { dismissals += 1 })
        session.finish()
        session.landingAction(for: session.primaryAction)()
        session.present(.menu)
        let replacement = snapshot(session)

        stop()

        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(snapshot(session).sessionRevision, replacement.sessionRevision)
        XCTAssertEqual(dismissals, 0)
        XCTAssertEqual(session.sheet, .menu)
    }

    @MainActor func testPanelStopSurvivesInterruptionAndDismissesOnce() throws {
        let session = exercise()
        session.present(.menu)
        var dismissals = 0
        let stop = try XCTUnwrap(session.panelStop {
            dismissals += 1
            session.sheet = nil
        })
        session.interrupt()
        XCTAssertEqual(session.phase, .paused)

        stop()
        stop()

        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(dismissals, 1)
        XCTAssertNil(session.sheet)
    }

    @MainActor func testLandingStopSurvivesPauseAndResumeAtSavedPosition() {
        var time = 0.0
        let session = exercise(uptime: { time })
        let stop = session.landingAction(for: session.primaryAction)
        let exerciseID = snapshot(session).sessionRevision
        time = 7.05
        session.sceneChanged(.active)
        session.pause()
        let position = session.position
        XCTAssertGreaterThan(position, 7)
        let resume = session.landingAction(for: session.primaryAction)

        resume()

        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(session.position, position, accuracy: 0.0001)
        XCTAssertNotNil(exerciseID)
        XCTAssertEqual(snapshot(session).sessionRevision, exerciseID)
        stop()
        XCTAssertEqual(session.phase, .home)
        let stopped = snapshot(session).revision
        stop()
        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(snapshot(session).revision, stopped)
    }

    @MainActor func testRepeatedRenderedResumeDoesNotTogglePlayback() {
        let session = exercise()
        defer { session.home() }
        session.pause()
        let resume = session.landingAction(for: session.primaryAction)

        resume()
        let resumed = snapshot(session)
        resume()

        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(snapshot(session).revision, resumed.revision)
    }

    @MainActor func testMenuResumeCannotRestartAfterStopOrResumeAnotherExercise() throws {
        let session = exercise()
        defer { session.home() }
        session.pause()
        let resume = session.panelToggle()
        let stop = try XCTUnwrap(session.panelStop {})
        resume()
        XCTAssertEqual(session.phase, .playing)
        stop()
        resume()
        XCTAssertEqual(session.phase, .home)

        session.landingAction(for: .start)()
        session.pause()
        resume()
        XCTAssertEqual(session.phase, .paused)
        session.panelToggle()()
        XCTAssertEqual(session.phase, .playing)
    }

    @MainActor func testResumeOnlyAppliesToThePauseThatOfferedIt() {
        let session = exercise()
        defer { session.home() }
        session.pause()
        let home = session.landingAction(for: .resume)
        let menu = session.panelToggle()
        home()
        session.pause()
        home()
        menu()
        XCTAssertEqual(session.phase, .paused)
        session.landingAction(for: .resume)()
        XCTAssertEqual(session.phase, .playing)
    }

    @MainActor func testFreshPlayStartsOnceAndImmediateStopCutsOffSilentSession() {
        let session = exercise()
        session.finish()
        let start = session.landingAction(for: session.primaryAction)

        start()
        let started = snapshot(session)
        start()

        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(snapshot(session).revision, started.revision)
        let stop = session.landingAction(for: session.primaryAction)
        stop()
        start()
        XCTAssertEqual(session.phase, .home)
        XCTAssertNil(session.sound.playhead)
        XCTAssertFalse(session.voice)
    }

    @MainActor func testSilentStopAfterBackgroundPauseIgnoresLatePoll() {
        var time = 0.0
        let session = exercise(uptime: { time })
        let stop = session.landingAction(for: session.primaryAction)
        session.sceneChanged(.background)
        XCTAssertEqual(session.phase, .paused)
        stop()
        time = 31
        session.sceneChanged(.active)

        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(session.pulse, 0)
        XCTAssertNil(session.sound.playhead)
        XCTAssertFalse(session.voice)
    }

    #if A5_HOST
    @MainActor func testCenteredLandingStopAfterHeadphoneSwapDoesNotOpenReviewOrStartOutput() {
        let session = exercise(mode: .centered)
        XCTAssertEqual(session.sound.starts, [0])
        let stop = session.landingAction(for: session.primaryAction)
        session.pause()
        session.sound.routeID = "synthetic-headphones-b"
        session.outputChanged()
        XCTAssertEqual(session.primaryAction, .review)

        stop()
        stop()

        XCTAssertEqual(session.phase, .home)
        XCTAssertNil(session.sheet)
        XCTAssertEqual(session.sound.starts, [0])
        XCTAssertNil(session.sound.playhead)
        XCTAssertFalse(session.voice)
    }

    @MainActor func testOldCenteredStopCutsOutputAfterReviewedResumeAtSavedPosition() {
        var time = 0.0
        let session = exercise(mode: .centered, uptime: { time })
        defer { session.home() }
        let stop = session.landingAction(for: session.primaryAction)
        time = 7.05
        session.sceneChanged(.active)
        session.sound.routeID = "synthetic-headphones-b"
        session.outputChanged()
        XCTAssertEqual(session.primaryAction, .review)
        XCTAssertNil(session.sound.playhead)
        let position = session.position

        // This is the existing, deliberate Resume row in Menu.
        session.panelToggle()()
        XCTAssertGreaterThan(position, 7)
        XCTAssertEqual(session.sound.starts, [0, position])
        XCTAssertEqual(session.sound.playhead, position)

        stop()

        XCTAssertEqual(session.phase, .home)
        XCTAssertNil(session.sound.playhead)
        XCTAssertEqual(session.sound.starts, [0, position])
        XCTAssertFalse(session.voice)
    }

    @MainActor func testTapsStopCancelsLateCuesAfterPauseAndResume() throws {
        UIImpactFeedbackGenerator.requests = 0
        var time = 0.0
        let session = exercise(mode: .taps, uptime: { time })
        defer { session.home() }
        time = 0.20
        session.sceneChanged(.active)
        XCTAssertEqual(UIImpactFeedbackGenerator.requests, 1)
        time = 3.3
        session.sceneChanged(.active)
        XCTAssertEqual(UIImpactFeedbackGenerator.requests, 1)
        let stop = try XCTUnwrap(session.panelStop {})
        session.sceneChanged(.background)
        let position = session.position
        time = 20
        session.sceneChanged(.active)
        XCTAssertEqual(UIImpactFeedbackGenerator.requests, 1)
        session.landingAction(for: session.primaryAction)()
        XCTAssertEqual(session.position, position, accuracy: 0.0001)

        stop()
        time = 22.5 // 100 ms after the next cue would have been due at 22.4.
        session.sceneChanged(.active)
        time = 50
        session.sceneChanged(.active)

        XCTAssertEqual(session.phase, .home)
        XCTAssertEqual(UIImpactFeedbackGenerator.requests, 1)
        XCTAssertEqual(session.sound.starts, [])
        XCTAssertFalse(session.voice)
    }
    #endif

    @MainActor private func exercise(
        mode: OutputMode = .silent,
        uptime: @escaping () -> TimeInterval = { ProcessInfo.processInfo.systemUptime }
    ) -> Session {
        let session = Session(persist: false, uptime: uptime)
        session.options = Preferences(duration: 30, mode: mode)
        session.landingAction(for: session.primaryAction)()
        XCTAssertEqual(session.phase, .playing)
        return session
    }

    @MainActor private func snapshot(_ session: Session) -> Snapshot {
        session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
    }
}
