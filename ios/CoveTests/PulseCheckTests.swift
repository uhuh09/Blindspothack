import XCTest
@testable import Cove

/// Scripted sensor streams exercise engineering decisions. These are not patient records.
final class PulseCheckTests: XCTestCase {
    private let usual = (0..<24).map { 70.0 + Double($0 % 5) }
    private let walk = [101.0, 103, 104, 105, 106, 107, 108]
    private typealias Activity = PulseCheck.Activity
    private typealias Finding = PulseCheck.Finding

    private func observer(_ activity: Activity? = .still, since: Double = -200) -> PulseCheck {
        var check = PulseCheck(history: .init(still: usual, walking: walk), started: 0)
        check.activity(activity, at: 0, since: since)
        return check
    }

    private func feed(_ check: inout PulseCheck, _ seconds: ClosedRange<Int>, walking: Bool = false,
                      cadence: Double = 1.6) {
        for second in seconds {
            let t = Double(second)
            if walking && second % 5 == 0 { check.steps(cadence, measured: t, received: t) }
            check.motion(acceleration: walking ? 1.8 : 0.04, rotation: walking ? 0.9 : 0.03, at: t)
        }
    }

    private func pair(_ first: Double?, _ second: Double?, activity: Activity = .still,
                      gap: Int = 20) -> Finding {
        var check = observer(activity)
        feed(&check, 0...40, walking: activity == .walking)
        check.pulse(first, context: activity, measured: 40, received: 40)
        feed(&check, 41...(40 + gap), walking: activity == .walking)
        let last = Double(40 + gap)
        check.pulse(second, context: activity, measured: last, received: last)
        return check.review[activity]
    }

    func testSeparateReferenceMinimumAndRobustRange() throws {
        let short = PulseCheck.History(still: Array(usual.prefix(11)), walking: Array(walk.dropLast()))
        XCTAssertNil(short.still)
        XCTAssertNil(short.walking)
        for bad in [Double.nan, .infinity, 0, 220] {
            XCTAssertNil(PulseCheck.Reference([bad] + usual, activity: .still))
        }
        let normal = try XCTUnwrap(observer().history.still)
        XCTAssertEqual(normal.center, 72)
        XCTAssertEqual(normal.threshold, 15)
        XCTAssertEqual(observer().history.walking?.threshold, 25)
        let mixed = Array(repeating: [60.0, 84.0], count: 12).flatMap { $0 }
        let variable = try XCTUnwrap(PulseCheck.Reference(mixed, activity: .still))
        XCTAssertGreaterThan(variable.threshold, normal.threshold)
    }

    func testWalkingValuesCannotBeScoredAgainstRest() {
        XCTAssertEqual(pair(101, 108), .higher)
        XCTAssertEqual(pair(101, 108, activity: .walking), .compared)
        XCTAssertEqual(pair(131, 132, activity: .walking), .higher)
        XCTAssertEqual(pair(79, 76, activity: .walking), .lower)
        XCTAssertEqual(pair(130, 129, activity: .walking), .compared)
        var check = PulseCheck(history: .init(still: usual, walking: []), started: 0)
        check.activity(.walking, at: 0, since: 0)
        feed(&check, 0...60, walking: true)
        XCTAssertEqual(check.status(at: 60), .missingHistory(.walking))
        XCTAssertEqual(check.review.walking, .insufficient)
    }

    func testTwoIndependentChangesInOneDirection() {
        XCTAssertEqual(pair(87, 88), .higher)
        XCTAssertEqual(pair(57, 55), .lower)
        XCTAssertEqual(pair(87, 57), .compared)
        XCTAssertEqual(pair(87, 86.9), .compared)
        XCTAssertEqual(pair(72, 87), .compared)
        XCTAssertEqual(pair(87, nil), .insufficient)
        XCTAssertEqual(pair(87, .nan), .insufficient)
        XCTAssertEqual(pair(87, 88, gap: 19), .insufficient)
        XCTAssertEqual(pair(87, 88, gap: 360), .higher)
        XCTAssertEqual(pair(87, 88, gap: 361), .insufficient)
    }

    func testNoiseAndMotionGapsBreakPairs() {
        for (a,r) in [(0.36,0.0),(0,0.41),(.nan,0),(0,.infinity),(-1,0),(0,-1)] {
            var check = observer()
            feed(&check, 0...20)
            check.pulse(90, context: .still, measured: 20, received: 20)
            check.motion(acceleration: a, rotation: r, at: 21)
            feed(&check, 22...48)
            check.pulse(92, context: .still, measured: 48, received: 48)
            XCTAssertEqual(check.review.still, .insufficient)
        }
        var missing = observer()
        feed(&missing, 0...20)
        missing.pulse(90, context: .still, measured: 20, received: 20)
        feed(&missing, 22...48)
        missing.pulse(92, context: .still, measured: 48, received: 48)
        XCTAssertEqual(missing.review.still, .insufficient)
    }

    func testNoDataIsNotANegativeResult() {
        var check = observer()
        feed(&check, 0...45)
        XCTAssertEqual(check.review.still, .insufficient)
        XCTAssertEqual(check.review.walking, .insufficient)
        XCTAssertEqual(check.status(at: 46.1), .waiting)
        XCTAssertEqual(check.status(at: 900), .waiting)
        XCTAssertFalse(check.inWindow(-1))
        XCTAssertFalse(check.inWindow(.nan))
    }

    func testInvalidSamplesAndNonmonotonicInputBreakPair() {
        for t in [20.0, 15, 39, 41, .nan, .infinity] {
            var check = observer()
            feed(&check, 0...20)
            check.pulse(90, context: .still, measured: 20, received: 20)
            feed(&check, 21...40)
            check.pulse(95, context: .still, measured: t, received: 40)
            XCTAssertEqual(check.review.still, .insufficient)
        }
        var late = observer()
        feed(&late, 0...20)
        late.pulse(90, context: .still, measured: 20, received: 20)
        feed(&late, 21...61)
        late.pulse(95, context: .still, measured: 40, received: 61)
        XCTAssertEqual(late.review.still, .insufficient)
    }

    func testCorroborationAndInvalidInterveningPulse() {
        for badContext in [nil, Activity.walking] {
            var check = observer()
            feed(&check, 0...20)
            check.pulse(90, context: .still, measured: 20, received: 20)
            feed(&check, 21...30)
            check.pulse(92, context: badContext, measured: 30, received: 30)
            feed(&check, 31...55)
            check.pulse(95, context: .still, measured: 55, received: 55)
            XCTAssertEqual(check.review.still, .insufficient)
        }
    }

    func testExcludeTransportUnknownAndAmbiguousStates() {
        for mask in 0..<16 {
            let result = PulseCheck.classify(confident: mask & 1 != 0, still: mask & 2 != 0,
                                             walking: mask & 4 != 0, other: mask & 8 != 0)
            XCTAssertEqual(result, mask == 3 ? .still : mask == 5 ? .walking : nil)
        }
        var check = observer(nil)
        feed(&check, 0...50)
        XCTAssertEqual(check.status(at: 50), .waiting)
    }

    func testPaceChangesAndStaleOrMissingStepsResetWalk() {
        for cadence in [nil, 0, 1.15, 2.4, Double.nan] {
            var check = observer(.walking)
            feed(&check, 0...40, walking: true)
            check.pulse(134, context: .walking, measured: 40, received: 40)
            check.steps(cadence, measured: 41, received: 41)
            feed(&check, 41...85, walking: true)
            check.pulse(135, context: .walking, measured: 85, received: 85)
            XCTAssertEqual(check.review.walking, .insufficient)
        }
        var check = observer(.walking)
        feed(&check, 0...40, walking: true)
        feed(&check, 41...53)
        XCTAssertEqual(check.status(at: 53), .waiting)
        check.steps(1.55, measured: 35, received: 53)
        XCTAssertEqual(check.status(at: 53), .waiting)
    }

    func testSwitchingActivitiesNeedsFreshEvidenceAndRecovery() {
        var check = observer(.walking)
        feed(&check, 0...40, walking: true)
        check.pulse(138, context: .walking, measured: 40, received: 40)
        check.activity(.still, at: 41, since: 41)
        feed(&check, 41...130)
        XCTAssertEqual(check.status(at: 130), .recovery)
        feed(&check, 131...145)
        XCTAssertEqual(check.status(at: 145), .settling)
        feed(&check, 146...147)
        check.pulse(95, context: .still, measured: 147, received: 147)
        XCTAssertEqual(check.review.still, .insufficient)
        feed(&check, 148...170)
        check.pulse(99, context: .still, measured: 170, received: 170)
        XCTAssertEqual(check.review.still, .higher)
        XCTAssertEqual(check.review.walking, .insufficient)
        XCTAssertEqual(observer().review.still, .insufficient)
    }

    func testNewWalkingSegmentAndOutOfOrderActivityBreakAPair() {
        var check = observer(.walking)
        feed(&check, 0...40, walking: true)
        check.pulse(134, context: .walking, measured: 40, received: 40)
        check.activity(.walking, at: 43, since: 42)
        feed(&check, 43...85, walking: true)
        check.pulse(135, context: .walking, measured: 85, received: 85)
        XCTAssertEqual(check.review.walking, .insufficient)
        check.activity(.walking, at: 41, since: 40)
        feed(&check, 86...135, walking: true)
        XCTAssertEqual(check.status(at: 135), .waiting)
        check.pulse(140, context: .walking, measured: 135, received: 135)
        XCTAssertEqual(check.review.walking, .insufficient)
    }

    func testSameReadingsCannotDistinguishAnOrdinaryEvent() {
        // Identical inputs, deliberately opposite fictional labels. The
        // sensor comparison must never be interpreted as a symptom label.
        let ordinary = pair(95, 99)
        let scriptedEpisode = pair(95, 99)
        XCTAssertEqual(ordinary, .higher)
        XCTAssertEqual(scriptedEpisode, ordinary)
        XCTAssertEqual(pair(72, 74), .compared)
    }

    func testTimerNeedsDeliberateArmingAndFiresOnlyOnce() {
        for delay in WristTapTimer.Delay.allCases {
            var timer = WristTapTimer(delay, now: 10)
            XCTAssertEqual(timer.tick(at: 10, frontmost: true, idle: true), .waiting(delay.rawValue))
            XCTAssertEqual(timer.tick(at: timer.deadline - 0.1, frontmost: true, idle: true), .waiting(1))
            XCTAssertEqual(timer.tick(at: timer.deadline, frontmost: true, idle: true), .start)
            XCTAssertEqual(timer.tick(at: timer.deadline + 0.1, frontmost: true, idle: true), .none)
        }
    }

    func testCancelledLateConflictingOrInterruptedTimerCannotRestart() {
        for (now, front, idle) in [(40.0,false,true),(40,true,false),(42,true,true),(8,true,true),(.nan,true,true)] {
            var timer = WristTapTimer(.short, now: 10)
            XCTAssertEqual(timer.tick(at: now, frontmost: front, idle: idle), .cancelled)
            XCTAssertEqual(timer.tick(at: 40, frontmost: true, idle: true), .none)
        }
        var timer = WristTapTimer(.minute, now: 0)
        timer.cancel()
        XCTAssertEqual(timer.tick(at: 60, frontmost: true, idle: true), .none)
    }
}
