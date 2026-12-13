import XCTest
@testable import Cove

final class CueTimingTests: XCTestCase {
    private var plans: [CuePlan] {
        [30, 90, 180].flatMap { duration in
            [true, false].flatMap { spatial in
                [true, false].map { CuePlan(duration: duration, spatial: spatial, spoken: $0) }
            }
        }
    }

    func testSeekIncludesExactMillisecondButNeverReplaysAPastCue() {
        for plan in plans {
            for cue in plan.cues {
                let ms = Int((cue.at * 1000).rounded())
                let at = Double(ms) / 1000
                var exact = CueCursor(plan, from: at)
                XCTAssertEqual(exact.take(at: at), cue)
                XCTAssertNil(exact.take(at: at))
                var past = CueCursor(plan, from: Double(ms + 1) / 1000)
                XCTAssertNil(past.take(at: Double(ms + 40) / 1000))
            }
        }
    }

    func testLatePollSkipsExpiredCuesAndIncludesThe150MillisecondDeadline() {
        for plan in plans {
            var timely = CueCursor(plan)
            for cue in plan.cues {
                let ms = Int((cue.at * 1000).rounded())
                XCTAssertNil(timely.take(at: Double(ms - 1) / 1000))
                XCTAssertEqual(timely.take(at: Double(ms) / 1000), cue)
                var deadline = CueCursor(plan)
                XCTAssertEqual(deadline.take(at: Double(ms + 150) / 1000), cue)
                XCTAssertNil(deadline.take(at: Double(ms + 150) / 1000))
                var expired = CueCursor(plan)
                XCTAssertNil(expired.take(at: Double(ms + 151) / 1000))
            }
        }
    }

    func testTapDeadlineAlsoHoldsWhenTheClockAddsElapsedTimeToASeek() {
        for plan in plans {
            for cue in plan.cues {
                let state = Snapshot(state: .playing, plan: plan, origin: 0, offset: cue.at)
                var resumed = CueCursor(plan, from: cue.at)
                XCTAssertEqual(resumed.take(at: state.position(now: 0.150)), cue)
                var expired = CueCursor(plan, from: cue.at)
                XCTAssertNil(expired.take(at: state.position(now: 0.150001)))
            }
        }
    }

    func testResumeKeepsPendingCuesButOnlyRepeatReplaysDeliveredOnes() {
        for plan in plans {
            let room = 2 * plan.third
            let pending = CueCursor(plan, from: room)
            var playing = CueCursor(plan, from: room, resuming: pending)
            XCTAssertEqual(playing.takePrompt(at: room), plan.spoken ? "room" : nil)
            XCTAssertEqual(playing.take(at: room)?.gain, 0)

            var resumed = CueCursor(plan, from: room, resuming: playing)
            XCTAssertNil(resumed.takePrompt(at: room))
            XCTAssertNil(resumed.take(at: room))
            var plain = plan
            plain.spoken = false
            var revoked = CueCursor(plain, from: room, resuming: resumed)
            XCTAssertNil(revoked.take(at: room))
            XCTAssertNil(revoked.takePrompt(at: plan.length - 2.65))
            XCTAssertEqual(revoked.take(at: plan.length - 2.65)?.pitch, 262)

            var repeated = CueCursor(plan, from: room)
            XCTAssertEqual(repeated.takePrompt(at: room), plan.spoken ? "room" : nil)
            XCTAssertEqual(repeated.take(at: room)?.gain, 0)
        }
    }

    func testSkippedGuidanceDoesNotDelayTheCurrentPromptOrPlayAtHalfASecond() {
        for var plan in plans where plan.spoken {
            plan.anchor = "feet"
            let times = [0, plan.duration * 1000 / 3, plan.duration * 2000 / 3, plan.duration * 1000 - 2650]
            for (ms, name) in zip(times, ["chime", "feet", "room", "finish"]) {
                var cursor = CueCursor(plan)
                let at = Double(ms) / 1000
                XCTAssertEqual(cursor.takePrompt(at: Double(ms + 499) / 1000), name)
                var resumed = CueCursor(plan, from: at, resuming: cursor)
                XCTAssertNil(resumed.takePrompt(at: at))
                var expired = CueCursor(plan)
                XCTAssertNil(expired.takePrompt(at: Double(ms + 500) / 1000))
            }
        }
    }
}
