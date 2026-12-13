import Foundation

/// A private, optional self-report. Store the current screen, never a history or a symptom label.
struct WristCheckIn {
    enum Step { case question, offer }
    enum Action { case yes, unsure, close, startTaps }
    enum Effect { case none, startWristTaps }

    struct Card: Equatable {
        let id = UUID()
        let step: Step
        let opened: ContinuousClock.Instant
        var deadline: ContinuousClock.Instant { opened.advanced(by: .seconds(60)) }
        // A quick second tap on an answer must not start the exercise.
        var startEnabled: ContinuousClock.Instant { opened.advanced(by: .milliseconds(400)) }
    }

    private(set) var card: Card?

    mutating func open(available: Bool, now: ContinuousClock.Instant = .now) {
        guard available, card == nil else { return }
        card = Card(step: .question, opened: now)
    }

    mutating func clear() { card = nil }

    mutating func respond(_ action: Action, from shown: Card, available: Bool,
                          now: ContinuousClock.Instant = .now) -> Effect {
        guard card == shown else { return .none }
        guard available, now >= shown.opened, now < shown.deadline else {
            clear()
            return .none
        }
        switch (shown.step, action) {
        case (_, .close):
            clear()
        case (.question, .yes), (.question, .unsure):
            card = Card(step: .offer, opened: now)
        case (.offer, .startTaps) where now >= shown.startEnabled:
            clear()
            return .startWristTaps
        default:
            break
        }
        return .none
    }
}
