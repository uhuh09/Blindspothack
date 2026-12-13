import XCTest
import WatchConnectivity
@testable import Cove

@MainActor
final class WatchSyncTests: XCTestCase {
    private func phone(_ mode: OutputMode = .taps) -> Session {
        let session = Session(persist: false, uptime: { 100 })
        session.options = Preferences(duration: 30, mode: mode, volume: 0)
        session.sceneChanged(.active)
        return session
    }

    private func request(_ action: Request, _ phone: Session, _ revision: Double = 0, age: Double = 0) -> Snapshot {
        phone.handle(action, revision: revision, sent: Date.now.timeIntervalSince1970 - age)
    }

    func testEndWinsInEitherDeliveryOrderWithoutRevivingTheSession() {
        for earlier in [Request.pause, .next, .repeatStep, .resume] {
            for endFirst in [false, true] {
                let session = phone()
                defer { session.home() }
                let playing = request(.start, session)
                let source = earlier == .resume ? request(.pause, session, playing.revision) : playing
                let first = request(endFirst ? .stop : earlier, session, source.revision)
                XCTAssertGreaterThan(first.revision, source.revision)
                let final = request(endFirst ? earlier : .stop, session, source.revision)
                XCTAssertEqual(final.state, .idle, "\(earlier) before End: \(!endFirst)")
                XCTAssertEqual(session.phase, .home)
                for stale in [Request.resume, .next, .repeatStep, .stop, .start] {
                    XCTAssertEqual(request(stale, session, source.revision).revision, final.revision)
                }
            }
        }
    }

    func testEndCannotCrossCompletionOrAReplacementSession() {
        let session = phone()
        defer { session.home() }
        let first = request(.start, session)
        let paused = request(.pause, session, first.revision)
        session.finish()
        let completed = request(.read, session)
        XCTAssertEqual(request(.stop, session, paused.revision).revision, completed.revision)
        let second = request(.start, session, completed.revision)
        XCTAssertEqual(second.state, .playing)
        for obsolete in [first.revision, paused.revision, completed.revision, second.revision.nextUp] {
            XCTAssertEqual(request(.stop, session, obsolete).revision, second.revision)
        }
        XCTAssertEqual(request(.stop, session, second.revision, age: 5).revision, second.revision)
        XCTAssertEqual(request(.stop, session, second.revision).state, .idle)
    }

    func testInterruptedAudioBlocksRemotePlaybackButEndStillWorks() {
        let session = phone(.centered)
        defer { session.home() }
        let playing = request(.start, session)
        XCTAssertEqual(playing.state, .playing)
        session.interrupt()
        session.outputChanged()
        let interrupted = request(.read, session)
        XCTAssertEqual(interrupted.state, .paused)
        for action in [Request.next, .repeatStep, .resume] {
            XCTAssertEqual(request(action, session, interrupted.revision).revision, interrupted.revision)
        }
        XCTAssertEqual(request(.stop, session, playing.revision, age: 5).state, .paused)
        XCTAssertEqual(request(.stop, session, playing.revision).state, .idle)
        XCTAssertNil(session.sound.playhead)
    }

    func testSilentAndTapsStayPausedWhileOffscreen() {
        for mode in [OutputMode.taps, .silent] {
            let session = phone(mode)
            defer { session.home() }
            session.sceneChanged(.background)
            XCTAssertEqual(request(.start, session).state, .idle)
            session.sceneChanged(.active)
            let playing = request(.start, session)
            session.sceneChanged(.background)
            let paused = request(.read, session)
            XCTAssertEqual(paused.state, .paused)
            for action in [Request.start, .resume, .next, .repeatStep] {
                XCTAssertEqual(request(action, session, paused.revision).revision, paused.revision)
            }
            XCTAssertNil(session.sound.playhead)
            XCTAssertEqual(request(.stop, session, playing.revision).state, .idle)
            session.sceneChanged(.active)
            XCTAssertEqual(session.phase, .home)
        }
    }

    func testDuplicateCommandsAndDelayedNavigationDoNotAdvanceTwice() {
        let session = phone()
        defer { session.home() }
        var previous = request(.read, session)
        for action in [Request.start, .next, .pause, .resume, .repeatStep, .next, .stop] {
            let next = request(action, session, previous.revision)
            XCTAssertGreaterThan(next.revision, previous.revision)
            XCTAssertEqual(request(action, session, previous.revision).revision, next.revision)
            XCTAssertEqual(request(.next, session, previous.revision).revision, next.revision)
            previous = next
        }
        XCTAssertEqual(previous.state, .idle)
    }

    #if targetEnvironment(simulator)
    func testInactiveWatchClearsAvailabilityWithoutWaitingForAnotherMessage() async throws {
        try XCTSkipUnless(WCSession.isSupported())
        let bridge = Bridge()
        var ready = true
        bridge.availability = { ready = $0 }
        // Invoke the delegate directly. No activation or pairing is needed.
        bridge.sessionDidBecomeInactive(.default)
        await withCheckedContinuation { continuation in
            DispatchQueue.main.async { continuation.resume() }
        }
        XCTAssertFalse(ready)
    }
    #endif

    func testMissingWatchDoesNotQueueACommandOrPreventLocalPlayback() {
        let bridge = Bridge()
        var replies = 0
        for command in [Request.start, .stop, .read] {
            bridge.ask(command, revision: 0) { reply in
                XCTAssertNil(reply)
                replies += 1
            }
        }
        XCTAssertEqual(replies, 3)
        let session = phone()
        XCTAssertFalse(session.watchReady)
        session.start()
        XCTAssertEqual(session.phase, .playing)
        session.home()
        XCTAssertEqual(session.phase, .home)
    }

    func testUnconfirmedEndRejectsLaterUpdatesUntilANewSessionOrConfirmation() throws {
        for missIdle in [false, true] {
            let session = phone()
            defer { session.home() }
            var watch = WristPlayback()
            let first = request(.start, session)
            let packet = try JSONDecoder().decode(Snapshot.self, from: JSONEncoder().encode(first))
            XCTAssertTrue(watch.accept(packet, now: first.origin))
            let next = request(.next, session, packet.revision)
            watch.endRemote()
            XCTAssertNil(watch.tick(now: first.origin + 0.2))
            XCTAssertFalse(watch.accept(next, now: next.origin))
            let paused = request(.pause, session, next.revision)
            XCTAssertFalse(watch.accept(paused, now: next.origin))
            let expired = request(.stop, session, packet.revision, age: 5)
            XCTAssertEqual(expired.state, .paused)
            XCTAssertFalse(watch.accept(expired, now: next.origin))
            XCTAssertTrue(watch.awaitingEnd)
            XCTAssertEqual(watch.state.state, .idle)
            let idle = request(.stop, session, packet.revision)
            XCTAssertEqual(idle.state, .idle)
            if !missIdle {
                XCTAssertTrue(watch.accept(idle, now: next.origin))
                XCTAssertFalse(watch.awaitingEnd)
            }
            let fresh = request(.start, session, idle.revision)
            XCTAssertTrue(watch.accept(fresh, now: fresh.origin))
            XCTAssertFalse(watch.awaitingEnd)
            XCTAssertFalse(watch.accept(idle, now: fresh.origin))
            XCTAssertFalse(watch.accept(fresh, now: fresh.origin))
            XCTAssertNotNil(watch.tick(now: fresh.origin + 0.2))
        }
    }

    func testResumePreservesDeliveredRoomCueWithOrWithoutThePausePacket() {
        for missPause in [false, true] {
            let session = phone()
            defer { session.home() }
            var watch = WristPlayback()
            session.start()
            session.play(2)
            let room = request(.read, session)
            XCTAssertTrue(watch.accept(room, now: room.origin - 0.4))
            XCTAssertNil(watch.tick(now: room.origin - 0.01))
            XCTAssertEqual(watch.tick(now: room.origin)?.at, 20)
            let paused = request(.pause, session, room.revision)
            if !missPause { XCTAssertTrue(watch.accept(paused, now: room.origin)) }
            let resumed = request(.resume, session, paused.revision)
            XCTAssertTrue(watch.accept(resumed, now: resumed.origin))
            XCTAssertNil(watch.tick(now: resumed.origin))
            let repeated = request(.repeatStep, session, resumed.revision)
            XCTAssertTrue(watch.accept(repeated, now: repeated.origin))
            XCTAssertEqual(watch.tick(now: repeated.origin)?.at, 20)
            XCTAssertNil(watch.tick(now: repeated.origin))
        }
    }

    func testSilentTemporarySilenceAndLegacyPacketsNeverAuthorizeATap() throws {
        for mode in [OutputMode.silent, .taps, .centered] {
            let session = phone(mode)
            defer { session.home() }
            session.start()
            var watch = WristPlayback()
            let first = request(.read, session)
            XCTAssertTrue(watch.accept(first, now: first.origin))
            XCTAssertEqual(watch.tick(now: first.origin + 0.2) != nil, mode != .silent)
            if mode == .centered {
                session.silence()
                let quiet = request(.read, session)
                XCTAssertTrue(watch.accept(quiet, now: quiet.origin))
                XCTAssertNil(watch.tick(now: quiet.origin + 2.96))
            }
        }
        let legacy = Snapshot(state: .playing, origin: 10, revision: 1)
        let packet = try JSONDecoder().decode(Snapshot.self, from: JSONEncoder().encode(legacy))
        var watch = WristPlayback()
        XCTAssertTrue(watch.accept(packet, now: 10))
        XCTAssertNil(watch.tick(now: 10.2))
    }

    func testWatchDeadlineSurvivesEpochSubtractionAtEveryDuration() {
        let origin = 1_780_000_000.0
        for duration in [30, 90, 180] {
            let plan = CuePlan(duration: duration)
            for delay in [0.0, 0.15, 0.150001, 0.151] {
                var watch = WristPlayback()
                let room = Snapshot(state: .playing, plan: plan, origin: origin, offset: 2 * plan.third,
                                    revision: 1, wristTaps: true)
                XCTAssertTrue(watch.accept(room, now: origin - 0.4))
                XCTAssertNil(watch.tick(now: origin - 0.001))
                XCTAssertEqual(watch.tick(now: origin + delay) != nil, delay <= 0.15)
                XCTAssertNil(watch.tick(now: origin + delay))
            }
        }
    }

    func testLateJoinSkipsMissedCuesAndExpiredScheduleCannotRevive() {
        var watch = WristPlayback()
        let playing = Snapshot(state: .playing, origin: 100, revision: 1, wristTaps: true)
        XCTAssertTrue(watch.accept(playing, now: 100.34))
        XCTAssertNil(watch.tick(now: 100.34))
        XCTAssertEqual(watch.tick(now: 102.96)?.atMs, 2940)
        XCTAssertNil(watch.tick(now: 102.96))
        var expired = playing
        expired.revision = 2
        XCTAssertTrue(watch.accept(expired, now: 130))
        XCTAssertEqual(watch.state.state, .idle)
        XCTAssertFalse(watch.accept(playing, now: 130))
        XCTAssertNil(watch.tick(now: 130))
    }
}
