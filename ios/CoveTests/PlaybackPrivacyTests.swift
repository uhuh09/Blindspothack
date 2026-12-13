import XCTest
@testable import Cove

@MainActor final class PlaybackPrivacyTests: XCTestCase {
    private func prepared(_ read: @escaping () -> String) -> Session {
        let session = Session(persist: false, sound: Sound(readOutputID: read), uptime: { 0 })
        session.options = Preferences(duration: 90, mode: .centered, volume: 0)
        session.start()
        session.play(1)
        XCTAssertNotNil(session.sound.playhead)
        session.pause()
        XCTAssertEqual(session.position, 30)
        return session
    }

    func testFirstResumeChecksOutputEvenBeforeNotification() {
        for other in ["speaker", "different-headset", ""] {
            var output = "first"
            let session = prepared { output }
            let stale = session.panelToggle()
            output = other
            session.playAudioFromControl()
            session.playAudioFromControl()
            stale()
            XCTAssertEqual(session.phase, .paused)
            XCTAssertEqual(session.primaryAction, .review)
            XCTAssertEqual(session.position, 30)
            XCTAssertNil(session.sound.playhead)
            session.panelStop(dismiss: {})?()
            XCTAssertEqual(session.phase, .home)
        }
    }

    func testSeekAndRemoteResumeCannotAdoptChangedOutput() {
        for request in [Request.next, .repeatStep, .resume] {
            var output = "first"
            let session = prepared { output }
            let paused = session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
            output = "speaker"
            let state = session.handle(request, revision: paused.revision, sent: Date.now.timeIntervalSince1970)
            XCTAssertEqual(state.state, .paused)
            XCTAssertEqual(session.primaryAction, .review)
            XCTAssertEqual(session.position, 30)
            XCTAssertNil(session.sound.playhead)
            XCTAssertEqual(session.handle(.stop, revision: paused.revision,
                                          sent: Date.now.timeIntervalSince1970).state, .idle)
        }
    }

    func testSameOutputResumesOnceAndNewStartUsesCurrentOutput() {
        var output = "first"
        let session = prepared { output }
        session.playAudioFromControl()
        session.playAudioFromControl()
        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(session.position, 30)
        XCTAssertNotNil(session.sound.playhead)
        session.home()
        output = "next"
        session.playAudioFromControl()
        XCTAssertEqual(session.position, 0)
        XCTAssertNotNil(session.sound.playhead)
        session.home()
    }

    func testASecondSwapRequiresAnotherReview() {
        var output = "first"
        let session = prepared { output }
        output = "second"
        session.outputChanged()
        session.present(.menu)
        let approved = session.panelToggle()
        output = "third"
        approved()
        XCTAssertEqual(session.primaryAction, .review)
        XCTAssertNil(session.sound.playhead)
        session.panelToggle()()
        XCTAssertEqual(session.phase, .playing)
        XCTAssertEqual(session.position, 30)
        session.home()
    }
}

extension PlaybackPrivacyTests {
    func testActivationCannotReplaceTheOutputAfterTheFirstCheck() {
        var changes = false
        var checks = 0
        let session = prepared {
            if changes { checks += 1 }
            return checks >= 2 ? "speaker" : "first"
        }
        changes = true
        session.playAudioFromControl()
        XCTAssertEqual(session.primaryAction, .review)
        XCTAssertNil(session.sound.playhead)
        session.home()
    }

    func testWristOnlyStaysLocalAndPairedStartDoesNotChangeItsMeaning() {
        let local = WristPlayback.StartChoice.wristOnly
        let both = WristPlayback.StartChoice.paired
        XCTAssertEqual(local.resolve(online: true), .localTaps)
        XCTAssertEqual(local.resolve(online: false), .localTaps)
        XCTAssertEqual(both.resolve(online: false), .unavailable)
        XCTAssertEqual(both.resolve(online: true), .requestPhone)
        XCTAssertEqual(Snapshot().plan.duration, 30)
    }

    func testQuietModesKeepManualCueReadingWithoutRequestingSpeech() {
        for mode in [OutputMode.silent, .taps, .centered] {
            let session = Session(persist: false, uptime: { 0 })
            session.options = Preferences(duration: 90, mode: mode, anchor: .color, volume: 0)
            session.start()
            if mode == .centered {
                XCTAssertEqual(session.automaticCue, session.instruction.1)
                session.silence()
            }
            let value = mode == .taps ? "Taps, 90 seconds" : "Silent, 90 seconds"
            for step in 0...2 {
                session.play(step)
                XCTAssertEqual(session.primaryValue, value)
                XCTAssertNil(session.automaticCue)
                XCTAssertNil(session.sound.playhead)
                if step == 1 { XCTAssertEqual(session.instruction.1, Anchor.color.cue) }
            }
            session.home()
            XCTAssertNil(session.automaticCue)
        }
    }
}

extension PlaybackPrivacyTests {
    func testUnconfirmedEndCanOnlyRetryTheOriginalPhoneExercise() throws {
        for replacement in [false, true] {
            let session = Session(persist: false, uptime: { 0 })
            session.options = Preferences(duration: 90, mode: .taps)
            session.sceneChanged(.active)
            session.start()
            defer { session.home() }
            func issue(_ action: Request, _ revision: Double = 0) -> Snapshot {
                session.handle(action, revision: revision, sent: Date.now.timeIntervalSince1970)
            }
            var wrist = WristPlayback()
            let a = issue(.read)
            XCTAssertTrue(wrist.accept(a, now: a.origin + 18))
            XCTAssertNil(wrist.retryRevision)
            wrist.endRemote()
            XCTAssertNil(wrist.tick(now: a.origin + 22.26))
            XCTAssertEqual(wrist.idleChoice(online: true), .wristOnly)
            let retry = try XCTUnwrap(wrist.retryRevision)
            XCTAssertEqual(retry, a.revision)
            session.pause()
            XCTAssertFalse(wrist.accept(issue(.read), now: a.origin + 26))
            XCTAssertEqual(session.phase, .paused)
            if replacement {
                session.home()
                session.start()
            } else {
                session.toggle()
            }
            let reply = issue(.stop, retry)
            XCTAssertEqual(reply.state, replacement ? .playing : .idle)
            XCTAssertTrue(wrist.accept(reply, now: a.origin + 27))
            XCTAssertNil(wrist.retryRevision)
            XCTAssertEqual(issue(.stop, retry).revision, reply.revision)
            if !replacement {
                XCTAssertNil(wrist.tick(now: a.origin + 30))
                XCTAssertEqual(wrist.idleChoice(online: true), .paired)
            }
        }
    }
}

extension PlaybackPrivacyTests {
    func testWristEndSurvivesPauseButCannotFollowAnotherExercise() {
        var watch = WristPlayback()
        let first = Snapshot(state: .playing, origin: 10, revision: 10, sessionRevision: 10)
        let paused = Snapshot(state: .paused, revision: 11, sessionRevision: 10)
        let replacement = Snapshot(state: .playing, origin: 12, revision: 12, sessionRevision: 12)
        XCTAssertTrue(watch.accept(first, now: 10))
        XCTAssertTrue(watch.permits(.pause, from: first))
        XCTAssertTrue(watch.accept(paused, now: 11))
        XCTAssertFalse(watch.permits(.pause, from: first))
        XCTAssertFalse(watch.permits(.resume, from: first))
        XCTAssertTrue(watch.permits(.stop, from: first))
        XCTAssertTrue(watch.accept(replacement, now: 12))
        XCTAssertFalse(watch.permits(.stop, from: first))
        XCTAssertFalse(watch.permits(.stop, from: paused))
        XCTAssertTrue(watch.permits(.stop, from: replacement))
    }
}
