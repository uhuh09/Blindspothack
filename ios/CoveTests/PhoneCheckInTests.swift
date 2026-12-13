import XCTest
@testable import Cove

@MainActor
final class PhoneCheckInTests: XCTestCase {
    func testPrivateTapsKeepPhoneSettingsAndNeverPublishAMatchingWatchSession() {
        let session = Session(persist: false)
        session.options = Preferences(duration: 180, mode: .centered, anchor: .feet, volume: 0)
        session.sceneChanged(.active)
        let offer = session.tapOffer()
        offer()
        XCTAssertTrue(session.silent)
        XCTAssertTrue(session.checkInTaps)
        XCTAssertEqual(session.stepLength, 10)
        XCTAssertEqual(session.instruction.0, "Notice each tap.")
        XCTAssertNil(session.sound.playhead)
        for command in [Request.read, .next, .start, .resume, .stop] {
            let response = session.handle(command, revision: 0, sent: Date.now.timeIntervalSince1970)
            XCTAssertEqual(response.state, .idle)
            XCTAssertNil(response.wristTaps)
            XCTAssertEqual(session.phase, .playing)
        }
        session.play(1)
        XCTAssertEqual(session.instruction.0, "Notice your feet.")
        session.sceneChanged(.background)
        XCTAssertEqual(session.phase, .paused)
        session.playAudioFromControl()
        XCTAssertEqual(session.phase, .paused)
        session.sceneChanged(.active)
        session.play(2)
        session.finish()
        XCTAssertFalse(session.checkInTaps)
        XCTAssertEqual(session.stepLength, 60)
        XCTAssertEqual(session.options.mode, .centered)
        XCTAssertEqual(session.options.duration, 180)
        let ended = session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
        XCTAssertEqual(ended.offset, 0)
        XCTAssertEqual(ended.state, .idle)
        offer()
        XCTAssertFalse(session.active)
    }

    func testPhoneOfferRequiresForegroundAndStopInvalidatesIt() {
        let session = Session(persist: false)
        session.tapOffer()()
        XCTAssertFalse(session.active)
        session.sceneChanged(.active)
        let offer = session.tapOffer()
        offer()
        session.home()
        offer()
        XCTAssertFalse(session.active)
        XCTAssertFalse(session.checkInTaps)
    }

    func testStaleControlsCannotChangeAReplacementExercise() {
        let session = Session(persist: false)
        session.options = Preferences(duration: 90, mode: .centered, volume: 0)
        session.sceneChanged(.active)
        session.tapOffer()()
        let callbacks = [session.panelStep(.next), session.panelStep(.silence), session.panelStep(.repeatStep)]
        session.home()
        session.start()
        defer { session.home() }
        let before = session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970)
        callbacks.forEach { $0() }
        XCTAssertEqual(session.handle(.read, revision: 0, sent: Date.now.timeIntervalSince1970).revision, before.revision)
        XCTAssertFalse(session.silent)
        XCTAssertEqual(session.step, 0)
    }
}
