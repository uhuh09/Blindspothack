// Independent, fictional one-decision trials. No sensor access and no app callbacks.
typealias Rule = VariabilityReplay
typealias Replay = WristSignalReplay

struct Pair {
    let ordinary: String
    let pulse: [Double]
    let motion: [Double]
    let changeMS: Double
    let ordinaryMS: Double

    init(_ ordinary: String, _ pulse: [Double], _ changeMS: Double, _ ordinaryMS: Double,
         motion: [Double] = [0.06, 0.07, 0.07, 0.05]) {
        self.ordinary = ordinary
        self.pulse = pulse
        self.motion = motion
        self.changeMS = changeMS
        self.ordinaryMS = ordinaryMS
    }

    var windows: [Replay.Window] {
        (0..<4).map { index in
            let end = (index + 1) * 30
            return Replay.Window(end: end, received: end + 2, pulse: pulse[index],
                                 motion: motion[index], quality: 0.95)
        }
    }
}

let pairs = [
    Pair("Waiting for results", [70, 71, 92, 94], 24, 24),
    Pair("Focused game",        [72, 68, 95, 97], 32, 48),
    Pair("Settling into rest",  [71, 70, 54, 52], 44, 59),
    Pair("Mental arithmetic",   [70, 73, 85, 88], 46, 28),
    Pair("Giving a toast",      [70, 70, 89, 90], 22, 23),
    Pair("Walking upstairs",    [71, 72, 95, 93], 21, 20, motion: [1.0, 1.5, 0.06, 0.07]),
    Pair("Doorbell",            [69, 70, 91, 72], 23, 23),
    Pair("Quiet reading",       [71, 70, 70, 71], 25, 46)
]

func sample(_ value: Double, delay: Int?) -> Rule.Sample? {
    delay.map { Rule.Sample(start: 60, end: 120, received: 120 + $0, milliseconds: value) }
}

func verify() {
    let windows = pairs[0].windows
    let valid = sample(35, delay: 0)!
    for rule in [Rule.drop30, .drop50] {
        let boundary = rule == .drop30 ? 35.0 : 25.0
        func decide(_ sdnn: Rule.Sample?, baseline: Double? = 50) -> Replay.Decision {
            rule.evaluate(windows, referenceBPM: 70, sdnn: sdnn, referenceMS: baseline)
        }
        precondition(decide(sample(boundary, delay: 0)) == .ask(receivedAt: 122))
        precondition(decide(sample(boundary, delay: 30)) == .ask(receivedAt: 150))
        precondition(decide(sample(boundary.nextUp, delay: 0)) == .noMatch)
        for delay in [nil, -1, 31] as [Int?] {
            precondition(decide(sample(boundary, delay: delay)) == .unavailable)
        }
        for value in [0.0, -1, .nan, .infinity] {
            precondition(decide(sample(value, delay: 0)) == .unavailable)
            precondition(decide(valid, baseline: value) == .unavailable)
        }
        precondition(decide(valid, baseline: nil) == .unavailable)
        var wrongMinute = valid
        wrongMinute.end -= 30
        wrongMinute.start -= 30
        precondition(decide(wrongMinute) == .unavailable)
        var wrongLength = valid
        wrongLength.start += 1
        precondition(decide(wrongLength) == .unavailable)
        for i in windows.indices {
            var incomplete = windows
            incomplete[i].worn = false
            precondition(rule.evaluate(incomplete, referenceBPM: 70, sdnn: valid, referenceMS: 50) == .unavailable)
        }
    }
}

struct Scores {
    var trials = 0
    var targets = 0
    var hits = 0
    var falseOffers = 0
    var available = 0
    var delays: [Int] = []

    mutating func record(_ decision: Replay.Decision, target: Bool) {
        trials += 1
        if target { targets += 1 }
        if decision == .unavailable { return }
        available += 1
        guard case let .ask(received) = decision else { return }
        if target {
            hits += 1
            delays.append(received - 60)
        } else {
            falseOffers += 1
        }
    }

    var passes: Bool {
        guard targets > 0, trials > targets else { return false }
        return hits * 2 >= targets && falseOffers == 0 && available * 5 >= trials * 4
    }
    var lag: String {
        let sorted = delays.sorted()
        let count = sorted.count
        if count == 0 { return "NA" }
        return String(Double(sorted[(count - 1) / 2] + sorted[count / 2]) / 2)
    }
}

verify()
print("rule,extra_delay_s,targets,hits,misses,controls,false_offers,evaluable,total,median_lag_s,passes")
for rule in Rule.allCases {
    for delay in [0, 30, 75, nil] as [Int?] {
        var scores = Scores()
        for pair in pairs {
            func decision(_ ms: Double) -> Replay.Decision {
                rule.evaluate(pair.windows, referenceBPM: 70, sdnn: sample(ms, delay: delay), referenceMS: 50)
            }
            let target = decision(pair.changeMS)
            let everyday = decision(pair.ordinaryMS)
            if pair.changeMS == pair.ordinaryMS || rule == .original {
                precondition(target == everyday, "Identical inputs diverged for \(pair.ordinary)")
            }
            scores.record(target, target: true)
            scores.record(everyday, target: false)
        }
        let n = scores.targets
        let counts = [n, scores.hits, n - scores.hits, scores.trials - n,
                      scores.falseOffers, scores.available, scores.trials]
        let columns = [rule.rawValue, delay.map(String.init) ?? "missing"]
            + counts.map(String.init) + [scores.lag, String(scores.passes)]
        print(columns.joined(separator: ","))
    }
}

// Retrospective sensitivity bound only. No labels or learned cutoff enter the detector.
if CommandLine.arguments.contains("--bounds") {
    let candidates = pairs.filter {
        if case .ask = Replay.evaluate($0.windows, reference: 70) { return true }
        return false
    }
    if let lowestControl = candidates.map(\.ordinaryMS).min() {
        // Any threshold accepting this control (or a larger value) has a false offer.
        for shift in [0.0, 1.0] {
            let possible = candidates.filter { $0.changeMS < lowestControl - shift }
            print("Post hoc, ordinary SDNN reduced by \(shift) ms. " +
                  "At most \(possible.count)/\(pairs.count) changes with zero ordinary flags.")
        }
    }
}
