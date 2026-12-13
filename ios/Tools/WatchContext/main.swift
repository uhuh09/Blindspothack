// Synthetic counterexamples only. Each trace has two interpretations, one ordinary
// and one with a fictional episode. Neither interpretation enters PulseCheck.
import Foundation

struct Trace {
    enum Condition { case steady, recovering, paceChange, noMotion, noSteps, delayed }
    let description: String
    let activity: PulseCheck.Activity
    let first: Double
    let second: Double
    let condition: Condition
    let expected: PulseCheck.Finding

    init(_ description: String, _ activity: PulseCheck.Activity, _ first: Double, _ second: Double,
         _ expected: PulseCheck.Finding, _ condition: Condition = .steady) {
        self.description = description
        self.activity = activity
        self.first = first
        self.second = second
        self.expected = expected
        self.condition = condition
    }

    func replay() -> PulseCheck.Finding {
        let history = PulseCheck.History(still: Array(repeating: 74, count: 24),
                                         walking: [102, 103, 104, 105, 106, 107, 108])
        var check = PulseCheck(history: history, started: 0)
        check.activity(activity, at: 0, since: condition == .recovering ? -5 : -200)
        let walk = activity == .walking
        for i in 0...900 {
            let time = Double(i) / 10
            if walk, i.isMultiple(of: 50), condition != .noSteps {
                let cadence = condition == .paceChange && i >= 500 ? 2.0 : 1.6
                check.steps(cadence, measured: time, received: time)
            }
            if condition != .noMotion || !(500...520).contains(i) {
                check.motion(acceleration: walk ? 1.8 : 0.04, rotation: walk ? 0.7 : 0.04, at: time)
            }
            if i == 400 { check.pulse(first, context: activity, measured: 39, received: time) }
            if i == 800 {
                let sampleTime = condition == .delayed ? 60.0 : 79.0
                check.pulse(second, context: activity, measured: sampleTime, received: time)
            }
        }
        return check.review[activity]
    }
}

let cases = [
    Trace("Exciting finish on TV", .still, 94, 97, .higher),
    Trace("Relaxing on the sofa", .still, 57, 56, .lower),
    Trace("Quiet reading", .still, 74, 73, .compared),
    Trace("Just sat down after stairs", .still, 95, 94, .insufficient, .recovering),
    Trace("Interrupted motion stream", .still, 98, 96, .insufficient, .noMotion),
    Trace("Late pulse sample", .still, 96, 92, .insufficient, .delayed),
    Trace("Steady uphill walk", .walking, 133, 136, .higher),
    Trace("Gentle downhill walk", .walking, 79, 78, .lower),
    Trace("Level walk", .walking, 106, 107, .compared),
    Trace("One jump during walk", .walking, 134, 106, .compared),
    Trace("Quickening pace", .walking, 131, 135, .insufficient, .paceChange),
    Trace("Step updates unavailable", .walking, 135, 136, .insufficient, .noSteps)
]

print("Invented, deliberately paired inputs. No clinical accuracy estimate.")
for context in [PulseCheck.Activity.still, .walking] {
    var shifts = 0, unchanged = 0, unavailable = 0
    for trace in cases where trace.activity == context {
        let ordinary = trace.replay()
        let fictionalEpisode = trace.replay()
        precondition(ordinary == trace.expected && ordinary == fictionalEpisode, trace.description)
        switch ordinary {
        case .higher, .lower, .both: shifts += 1
        case .compared: unchanged += 1
        case .insufficient: unavailable += 1
        }
        print("\(trace.description) / identical episode inputs -> \(ordinary)")
    }
    print("\(context), per label: \(shifts) repeated shifts, \(unchanged) without a repeated shift, \(unavailable) insufficient")
}
