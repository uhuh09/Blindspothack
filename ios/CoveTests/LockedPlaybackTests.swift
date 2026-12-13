import AppIntents
import XCTest
@testable import Cove

@MainActor
final class LockedPlaybackTests: XCTestCase {
    private func play(_ session: Session) async throws {
        let manager = AppDependencyManager()
        let action = CoveAudioAction(session: session)
        manager.add(dependency: action)
        try await PlayCoveAudio(manager: manager)(donate: false) as Void
    }

    private func snapshot(_ session: Session) -> Snapshot {
        session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
    }

    func testOnlyTheAudioControlCanPlayWithoutOpeningCove() {
        XCTAssertEqual(PlayCoveAudio.authenticationPolicy, .alwaysAllowed)
        XCTAssertFalse(PlayCoveAudio.openAppWhenRun)
        XCTAssertFalse(PlayCoveAudio.isDiscoverable)
        XCTAssertEqual(BeginCove.authenticationPolicy, .requiresLocalDeviceAuthentication)
        if #available(iOS 18, *) {
            XCTAssertEqual(OpenCoveSession.authenticationPolicy, .requiresLocalDeviceAuthentication)
        }
        if #available(iOS 26, *) {
            XCTAssertEqual(PlayCoveAudio.supportedModes, .background)
        }
        if #available(iOS 27, *) {
            XCTAssertEqual(PlayCoveAudio.allowedExecutionTargets, .main)
        }
    }

    func testBackgroundPlayStartsOnceAndResumesAnOrdinaryPauseInPlace() async throws {
        for mode in [OutputMode.spatial, .centered] {
            let session = Session(persist: false, uptime: { 0 })
            session.options = Preferences(duration: 30, mode: mode, volume: 0)
            defer { session.home() }
            session.sceneChanged(.background)
            try await play(session)
            XCTAssertEqual(session.phase, .playing)
            XCTAssertNotNil(session.sound.playhead)
            XCTAssertFalse(session.voice)
            XCTAssertFalse(snapshot(session).plan.spoken)
            XCTAssertEqual(snapshot(session).plan.spatial, mode == .spatial)
            XCTAssertEqual(session.sound.level, 0)

            session.play(1)
            let before = snapshot(session)
            try await play(session)
            XCTAssertEqual(snapshot(session).revision, before.revision)
            session.pause()
            XCTAssertNil(session.sound.playhead)
            try await play(session)
            XCTAssertEqual(session.phase, .playing)
            XCTAssertEqual(snapshot(session).offset, 10)
            XCTAssertNotNil(session.sound.playhead)
            XCTAssertNil(session.sheet)
        }
    }

    func testSilentTapsAndTemporarySilenceCannotStartSound() async throws {
        for mode in [OutputMode.silent, .taps, .centered] {
            let session = Session(persist: false)
            session.options = Preferences(duration: 30, mode: mode, volume: 0)
            defer { session.home() }
            if mode == .centered {
                session.sceneChanged(.active)
                session.start()
                session.silence()
            }
            session.sceneChanged(.background)
            let before = snapshot(session)
            try await play(session)
            XCTAssertEqual(snapshot(session).revision, before.revision)
            XCTAssertTrue(session.silent)
            XCTAssertNil(session.sound.playhead)
            XCTAssertFalse(session.voice)
        }
    }

    func testPlayAndRemoteResumeCannotSkipAudioReviewAndStopStillWorks() async throws {
        let session = Session(persist: false)
        session.options = Preferences(duration: 30, mode: .centered, volume: 0)
        defer { session.home() }
        session.sceneChanged(.background)
        for event in [session.interrupt, session.outputChanged, { session.pause(); session.outputChanged() }] {
            try await play(session)
            XCTAssertEqual(session.phase, .playing)
            event()
            let paused = snapshot(session)
            XCTAssertEqual(session.primaryAction, .review)
            try await play(session)
            for action in [Request.resume, .next, .repeatStep] {
                let blocked = session.handle(action, revision: paused.revision, sent: Date.now.timeIntervalSince1970)
                XCTAssertEqual(blocked.revision, paused.revision)
            }
            XCTAssertEqual(session.phase, .paused)
            XCTAssertNil(session.sound.playhead)
            XCTAssertNil(session.sheet)
            let stopped = session.handle(.stop, revision: paused.revision, sent: Date.now.timeIntervalSince1970)
            XCTAssertEqual(stopped.state, .idle)
            session.sceneChanged(.active)
            session.sceneChanged(.background)
            XCTAssertEqual(session.phase, .home)
        }
    }

    func testUnregisteredControlFailsWithoutStartingLater() async {
        let intent = PlayCoveAudio(manager: AppDependencyManager())
        do {
            try await intent(donate: false) as Void
            XCTFail("Missing phone action must reject playback")
        } catch {
            XCTAssertEqual((error as? CocoaError)?.code, .featureUnsupported)
        }
    }
}

extension LockedPlaybackTests {
    func testStopControlEndsPlayingPausedAndReviewWithoutOpeningOrRestarting() async throws {
        XCTAssertEqual(StopCoveAudio.authenticationPolicy, .alwaysAllowed)
        XCTAssertFalse(StopCoveAudio.openAppWhenRun)
        XCTAssertFalse(StopCoveAudio.isDiscoverable)
        if #available(iOS 26, *) { XCTAssertEqual(StopCoveAudio.supportedModes, .background) }
        if #available(iOS 27, *) { XCTAssertEqual(StopCoveAudio.allowedExecutionTargets, .main) }
        let session = Session(persist: false)
        defer { session.home() }
        session.options = Preferences(duration: 30, mode: .centered, volume: 0)
        session.sceneChanged(.background)
        let manager = AppDependencyManager()
        let stop = CoveStopAction(session: session)
        manager.add(dependency: stop)
        for prepare in [{}, { session.pause() }, { session.outputChanged() }] {
            try await play(session)
            XCTAssertEqual(session.phase, .playing)
            prepare()
            try await StopCoveAudio(manager: manager)(donate: false) as Void
            XCTAssertNil(session.sound.playhead)
            XCTAssertEqual(session.phase, .home)
            XCTAssertNil(session.sheet)
            let stopped = snapshot(session)
            try await StopCoveAudio(manager: manager)(donate: false) as Void
            XCTAssertEqual(snapshot(session).revision, stopped.revision)
            XCTAssertFalse(session.active)
        }
    }
}
