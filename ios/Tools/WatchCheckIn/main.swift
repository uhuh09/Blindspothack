// Compile with ios/Shared/WristSignalReplay.swift and -D DEBUG on a Mac.
// All values are invented. The labels below never enter the rule.
import Foundation

typealias Replay = WristSignalReplay

struct Pair {
    let ordinary: String
    let reference: Double
    let pulse: [Double]
    let motion: [Double]

    func samples(delay: Int?) -> [Replay.Window] {
        (0..<4).map { i in
            let end = (i + 1) * 30
            let receipt = i == 3 ? delay.map { end + $0 } : end + 2
            return Replay.Window(end: end, received: receipt, pulse: pulse[i], motion: motion[i], quality: 0.92)
        }
    }
}

// One scripted change at 60 seconds and one ordinary control for each trace.
// This adversarial set tests ambiguity. It cannot estimate the frequency of any pattern.
let pairs = [
    Pair(ordinary: "exciting finish", reference: 67, pulse: [67, 69, 85, 86], motion: [0.03, 0.07, 0.08, 0.03]),
    Pair(ordinary: "settling into rest", reference: 85, pulse: [82, 85, 65, 64], motion: [0.02, 0.06, 0.08, 0.07]),
    Pair(ordinary: "surprise", reference: 77, pulse: [74, 73, 99, 78], motion: [0.02, 0.08, 0.06, 0.09]),
    Pair(ordinary: "changing pace", reference: 80, pulse: [81, 83, 96, 61], motion: [0.01, 0.09, 0.04, 0.06]),
    Pair(ordinary: "reading", reference: 64, pulse: [64, 65, 64, 64], motion: [0.04, 0.03, 0.04, 0.05]),
    Pair(ordinary: "carrying laundry", reference: 73, pulse: [77, 72, 92, 99], motion: [0.03, 0.09, 1.08, 0.74]),
    Pair(ordinary: "after a walk", reference: 71, pulse: [94, 92, 89, 87], motion: [1.02, 0.84, 0.05, 0.09]),
    Pair(ordinary: "talking", reference: 81, pulse: [80, 78, 92, 91], motion: [0.09, 0.07, 0.08, 0.10])
]
let delays: [Int?] = [0, 10, 30, 75, nil]

struct Metrics {
    var trials = 0
    var missing = 0
    var falseOffers = 0
    var lags: [Int] = []

    mutating func record(change: Replay.Decision, control: Replay.Decision) {
        trials += 1
        if case .unavailable = change { missing += 1 }
        if case let .ask(received) = change { lags.append(received - 60) }
        if case .ask = control { falseOffers += 1 }
    }

    func printRow(_ rule: Replay.Rule, _ delivery: String) {
        let sorted = lags.sorted()
        let n = sorted.count
        let median = n == 0 ? "NA" : String(Double(sorted[(n - 1) / 2] + sorted[n / 2]) / 2)
        let perHour = Double(falseOffers * 60) / Double(trials)
        print("\(rule),\(delivery),\(trials),\(n),\(trials - n),\(falseOffers),\(perHour),\(trials - missing),\(missing),\(median)")
    }
}

print("rule,delay_seconds,pairs,flagged,missed,ordinary_prompts,ordinary_per_scored_hour,evaluable,abstained,median_seconds_from_change")
for rule in Replay.Rule.allCases {
    var total = Metrics()
    for delay in delays {
        var group = Metrics()
        for pair in pairs {
            let a = pair.samples(delay: delay)
            let b = pair.samples(delay: delay)
            precondition(a == b)
            let change = Replay.evaluate(a, reference: pair.reference, rule: rule)
            let control = Replay.evaluate(b, reference: pair.reference, rule: rule)
            precondition(change == control, "Matched pair diverged: \(pair.ordinary)")
            if let delay, delay <= 30 {
                precondition(change != .unavailable)
                if case let .ask(time) = change { precondition(time == 120 + delay) }
            } else {
                precondition(change == .unavailable)
            }
            group.record(change: change, control: control)
            total.record(change: change, control: control)
        }
        group.printRow(rule, delay.map(String.init) ?? "missing")
    }
    total.printRow(rule, "all")
}
