import XCTest
@testable import Cove

final class PulseCheckTests: XCTestCase {
    private let usual = (0..<24).map { 70.0 + Double($0 % 5) }

    private func quiet(_ through: Int = 20) throws -> PulseChange {
        var detector = PulseChange(reference: try XCTUnwrap(.init(usual)))
        for second in 0...through { detector.motion(0.04, at: Double(second)) }
        return detector
    }

    private func pair(_ first: Double?, _ second: Double?, gap: Int = 20) throws -> PulseChange {
        var detector = try quiet()
        detector.pulse(first, measured: 20, received: 20)
        for s in 21...(20 + gap) { detector.motion(0.04, at: Double(s)) }
        detector.pulse(second, measured: Double(20 + gap), received: Double(20 + gap))
        return detector
    }

    func testBaselineUsesQuietHistoryAndRejectsInsufficientOrImpossibleReadings() throws {
        XCTAssertNil(PulseChange.Reference(Array(usual.prefix(11))))
        for bad in [Double.nan, .infinity, 0, 220] {
            XCTAssertNil(PulseChange.Reference([bad] + usual))
        }
        let normal = try XCTUnwrap(PulseChange.Reference(usual))
        XCTAssertEqual(normal.center, 72)
        XCTAssertEqual(normal.threshold, 15)
        let variable = try XCTUnwrap(PulseChange.Reference(Array(repeating: [60.0, 84.0], count: 12).flatMap { $0 }))
        XCTAssertGreaterThan(variable.threshold, normal.threshold)
    }

    func testRiseOrFallRequiresTwoIndependentObservationsInTheSameDirection() throws {
        XCTAssertTrue(try pair(87, 88).matched)
        XCTAssertTrue(try pair(57, 55).matched)
        XCTAssertFalse(try pair(87, 57).matched)
        XCTAssertFalse(try pair(87, 86.9).matched)
        XCTAssertFalse(try pair(72, 87).matched)
        XCTAssertFalse(try pair(87, nil).matched)
        XCTAssertFalse(try pair(87, .nan).matched)
        XCTAssertFalse(try pair(87, 88, gap: 19).matched)
        XCTAssertFalse(try pair(87, 88, gap: 361).matched)
    }

    func testMotionMissingOrSpikingDuringTheGapBreaksThePair() throws {
        for acceleration in [nil, 0.36, .nan, -1] as [Double?] {
            var detector = try quiet()
            detector.pulse(90, measured: 20, received: 20)
            if let acceleration { detector.motion(acceleration, at: 21) }
            for second in 22...50 { detector.motion(0.01, at: Double(second)) }
            detector.pulse(92, measured: 50, received: 50)
            XCTAssertFalse(detector.matched)
            XCTAssertTrue(detector.confirming(at: 50))
        }
    }

    func testLateDuplicateReorderedOrFutureReadingsCannotConfirm() throws {
        for measured in [20.0, 15, 39, 41, .nan] {
            var detector = try quiet()
            detector.pulse(90, measured: 20, received: 20)
            for second in 21...40 { detector.motion(0.05, at: Double(second)) }
            detector.pulse(95, measured: measured, received: 40)
            XCTAssertFalse(detector.matched)
        }
        var late = try quiet()
        late.pulse(90, measured: 20, received: 20)
        for second in 21...61 { late.motion(0.05, at: Double(second)) }
        late.pulse(95, measured: 40, received: 61)
        XCTAssertFalse(late.matched)
    }

    func testNoInferenceFromQuietAloneAndNoLingeringCandidate() throws {
        var detector = try quiet(14)
        XCTAssertFalse(detector.isQuiet(at: 14))
        detector.pulse(92, measured: 14, received: 14)
        XCTAssertFalse(detector.confirming(at: 15))
        detector = try pair(95, 93)
        XCTAssertFalse(detector.isQuiet(at: 42))
        detector.motion(0.8, at: 40.2)
        XCTAssertFalse(detector.matched)
        detector = try pair(95, 93)
        detector.pulse(72, measured: 40.2, received: 40.2)
        XCTAssertFalse(detector.matched)
    }

    func testAskFirstOnlyEmitsOneOffer() {
        var gate = PulseGate(choice: .ask, started: 0)
        XCTAssertEqual(gate.tick(at: 20, eligible: true, matched: false), .none)
        XCTAssertEqual(gate.tick(at: 51, eligible: true, matched: true), .offer)
        XCTAssertEqual(gate.tick(at: 60, eligible: true, matched: true), .none)
        XCTAssertNil(gate.deadline)
    }

    func testAutomaticTapsRequireTheWholeCountdownAndFireOnlyOnce() {
        var gate = PulseGate(choice: .automaticTaps, started: 0)
        XCTAssertEqual(gate.tick(at: 55, eligible: true, matched: true), .none)
        XCTAssertEqual(gate.deadline, 60)
        XCTAssertEqual(gate.tick(at: 59.99, eligible: true, matched: true), .none)
        XCTAssertEqual(gate.tick(at: 60, eligible: true, matched: true), .wristTaps)
        XCTAssertEqual(gate.tick(at: 61, eligible: true, matched: true), .none)
    }

    func testCancelInterruptionAndMissedDeadlineCannotResumeAutomatically() {
        for (now, eligible, matched) in [(59.0, true, false), (60, false, true), (62, true, true),
                                        (54, true, true), (.nan, true, true)] {
            var gate = PulseGate(choice: .automaticTaps, started: 0)
            XCTAssertEqual(gate.tick(at: 55, eligible: true, matched: true), .none)
            XCTAssertEqual(gate.tick(at: now, eligible: eligible, matched: matched), .cancelled)
            XCTAssertEqual(gate.tick(at: 65, eligible: true, matched: true), .none)
        }
        var gate = PulseGate(choice: .automaticTaps, started: 0)
        _ = gate.tick(at: 55, eligible: true, matched: true)
        gate.cancel()
        XCTAssertEqual(gate.tick(at: 60, eligible: true, matched: true), .none)
    }

    func testOneQuietPeriodEndsWithoutAnActionWhenTimeRunsOut() {
        var gate = PulseGate(choice: .automaticTaps, started: 10)
        XCTAssertEqual(gate.tick(at: 905, eligible: true, matched: true), .expired)
        var ask = PulseGate(choice: .ask, started: 10)
        XCTAssertEqual(ask.tick(at: 910, eligible: true, matched: true), .expired)
    }
}

extension PulseCheckTests {
    func testFreshnessContinuesThroughCountdownEvenWithGoodMotion() throws {
        var detector = try pair(92, 95)
        for second in 41...56 { detector.motion(0.01, at: Double(second)) }
        XCTAssertFalse(detector.freshMatch(at: 56))
    }

    func testLoweredWristGetsAtMostOneAlertAndNeverAnUnseenStart() {
        for choice in [PulseGate.Choice.ask, .automaticTaps] {
            var gate = PulseGate(choice: choice, started: 0)
            XCTAssertEqual(gate.tick(at: 40, eligible: true, matched: true, active: false), .alert)
            XCTAssertEqual(gate.tick(at: 45, eligible: true, matched: true, active: false), .none)
            XCTAssertNil(gate.deadline)
            XCTAssertEqual(gate.tick(at: 51, eligible: true, matched: true), .cancelled)
            XCTAssertEqual(gate.tick(at: 52, eligible: true, matched: true), .none)
        }
    }

    func testWakeRequiresFreshEvidenceAndAFullVisibleCountdown() {
        var gate = PulseGate(choice: .automaticTaps, started: 0)
        XCTAssertEqual(gate.tick(at: 40, eligible: true, matched: true, active: false), .alert)
        XCTAssertEqual(gate.tick(at: 43, eligible: true, matched: true), .none)
        XCTAssertEqual(gate.deadline, 48)
        XCTAssertEqual(gate.tick(at: 48, eligible: true, matched: true, active: false), .cancelled)
        var ask = PulseGate(choice: .ask, started: 0)
        XCTAssertEqual(ask.tick(at: 40, eligible: true, matched: true, active: false), .alert)
        XCTAssertEqual(ask.tick(at: 41, eligible: true, matched: false), .cancelled)
    }
}
