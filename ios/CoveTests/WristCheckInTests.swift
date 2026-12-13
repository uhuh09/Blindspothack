import XCTest
@testable import Cove

final class WristCheckInTests: XCTestCase {
    private let now = ContinuousClock.now

    func testClosedOrUnavailableCheckInDoesNothing() throws {
        var check = WristCheckIn()
        check.open(available: false, now: now)
        XCTAssertNil(check.card)
        check.open(available: true, now: now)
        let question = try XCTUnwrap(check.card)
        XCTAssertEqual(question.step, .question)
        XCTAssertEqual(check.respond(.startTaps, from: question, available: true, now: now), .none)
        XCTAssertEqual(check.respond(.close, from: question, available: true, now: now), .none)
        XCTAssertNil(check.card)
        XCTAssertEqual(check.respond(.yes, from: question, available: true, now: now), .none)
        XCTAssertNil(check.card)
    }

    func testBothAnswersOnlyOfferAndStartIsExplicitAndSingleUse() throws {
        for action in [WristCheckIn.Action.yes, .unsure] {
            var check = WristCheckIn()
            check.open(available: true, now: now)
            let question = try XCTUnwrap(check.card)
            XCTAssertEqual(check.respond(action, from: question, available: true, now: now), .none)
            let offered = try XCTUnwrap(check.card)
            XCTAssertEqual(offered.step, .offer)
            XCTAssertEqual(check.respond(action, from: question, available: true, now: now), .none)
            XCTAssertEqual(check.respond(.startTaps, from: offered, available: true, now: now), .none)
            let later = now.advanced(by: .seconds(1))
            XCTAssertEqual(check.respond(.startTaps, from: offered, available: true, now: later), .startWristTaps)
            XCTAssertNil(check.card)
            XCTAssertEqual(check.respond(.startTaps, from: offered, available: true, now: later), .none)
        }
    }

    func testNoAnswerAndNotNowCannotRestartEvenWithAReplacementOffer() throws {
        var check = WristCheckIn()
        check.open(available: true, now: now)
        let question = try XCTUnwrap(check.card)
        XCTAssertEqual(check.respond(.yes, from: question, available: true, now: question.deadline), .none)
        XCTAssertNil(check.card)
        func freshOffer() throws -> WristCheckIn.Card {
            check.open(available: true, now: now)
            let shown = try XCTUnwrap(check.card)
            XCTAssertEqual(check.respond(.yes, from: shown, available: true, now: now), .none)
            return try XCTUnwrap(check.card)
        }
        let first = try freshOffer()
        XCTAssertEqual(check.respond(.close, from: first, available: true, now: now), .none)
        let next = try freshOffer()
        XCTAssertEqual(check.respond(.startTaps, from: first, available: true, now: first.startEnabled), .none)
        XCTAssertEqual(check.card, next)
        XCTAssertEqual(check.respond(.startTaps, from: next, available: true, now: next.deadline), .none)
        XCTAssertNil(check.card)
    }

    func testLeavingTheAppOrReceivingPhonePlaybackCancelsTheOffer() throws {
        for cleared in [true, false] {
            var check = WristCheckIn()
            check.open(available: true, now: now)
            let question = try XCTUnwrap(check.card)
            XCTAssertEqual(check.respond(.unsure, from: question, available: true, now: now), .none)
            let shown = try XCTUnwrap(check.card)
            if cleared { check.clear() }
            XCTAssertEqual(check.respond(.startTaps, from: shown, available: cleared, now: shown.startEnabled), .none)
            XCTAssertNil(check.card)
        }
    }

    #if DEBUG && targetEnvironment(simulator)
    private typealias Replay = WristSignalReplay
    private var inputs: [Replay.Window] {
        (1...4).map { i in
            Replay.Window(end: 30 * i, received: 30 * i + 1, pulse: i <= 2 ? 72 : 87,
                          motion: 0.12, quality: 0.8)
        }
    }

    func testMatchedEverydayCaseIsIndistinguishableFromScriptedChange() {
        XCTAssertEqual(Replay.example("rise"), .ask(receivedAt: 123))
        XCTAssertEqual(Replay.example("suspense"), Replay.example("rise"))
        XCTAssertEqual(Replay.example("fall"), .ask(receivedAt: 123))
        XCTAssertEqual(Replay.example("walk"), .noMatch)
        for name in ["missing", "late", "unknown"] {
            XCTAssertEqual(Replay.example(name), .unavailable)
        }
    }

    func testDecisionUsesArrivalAndDoesNotFillGaps() {
        var samples = inputs
        samples[3].received = 150
        XCTAssertEqual(Replay.evaluate(samples, reference: 72), .ask(receivedAt: 150))
        for time in [151, 119, nil] as [Int?] {
            samples[3].received = time
            XCTAssertEqual(Replay.evaluate(samples, reference: 72), .unavailable)
        }
        XCTAssertEqual(Replay.evaluate([inputs[0], inputs[1], inputs[1], inputs[3]], reference: 72), .unavailable)
        XCTAssertEqual(Replay.evaluate([inputs[0], inputs[2], inputs[1], inputs[3]], reference: 72), .unavailable)
        XCTAssertEqual(Replay.evaluate(Array(inputs.dropFirst()), reference: 72), .unavailable)
    }

    func testUnusableSamplesOrAbsentReferenceWithholdTheQuestion() {
        for ref in [nil, 0, .infinity, .nan] as [Double?] {
            XCTAssertEqual(Replay.evaluate(inputs, reference: ref), .unavailable)
        }
        let mutations: [(inout Replay.Window) -> Void] = [
            { $0.pulse = nil }, { $0.pulse = .nan }, { $0.pulse = 800 },
            { $0.motion = nil }, { $0.motion = -1 }, { $0.motion = .infinity },
            { $0.worn = false }, { $0.quality = 0.79 }, { $0.quality = .nan }
        ]
        for mutate in mutations {
            for i in inputs.indices {
                var sample = inputs
                mutate(&sample[i])
                XCTAssertEqual(Replay.evaluate(sample, reference: 72), .unavailable)
            }
        }
    }

    func testReversalAndSingleSpikeDoNotCount() {
        for bpm in [57.0, 72, 86.99] {
            var sample = inputs
            sample[3].pulse = bpm
            XCTAssertEqual(Replay.evaluate(sample, reference: 72), .noMatch)
        }
    }

    func testMovementAndRecoverySeparateTheThreeRules() {
        var sample = inputs
        sample[2].motion = 0.13
        XCTAssertEqual(Replay.evaluate(sample, reference: 72, rule: .pulse), .ask(receivedAt: 121))
        XCTAssertEqual(Replay.evaluate(sample, reference: 72, rule: .pulseAndMotion), .noMatch)
        sample = inputs
        sample[0].pulse = 81
        XCTAssertEqual(Replay.evaluate(sample, reference: 72, rule: .pulseAndMotion), .ask(receivedAt: 121))
        XCTAssertEqual(Replay.evaluate(sample, reference: 72), .noMatch)
    }
    #endif
}
