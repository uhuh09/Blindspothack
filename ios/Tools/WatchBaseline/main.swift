import Foundation

// Invented examples only. Neither the name nor any label enters the detection code.
typealias Original = WristSignalReplay
typealias Window = Original.Window
typealias Decision = Original.Decision

struct Pair {
    enum History { case narrow, rise, fall, broad }
    let ordinary: String
    let shifts: [Double]
    var history: History = .narrow
    var recentWalk = false

    func make(_ delay: Int?) -> [Window] {
        let cycle: [Double] = history == .broad ? [-6, -5, 0, 5, 6] : [-2, -1, 0, 1, 2]
        var offsets = (0..<20).map { cycle[$0 % cycle.count] }
        if history == .rise { offsets[4] = 20 }
        if history == .fall { offsets[0] = -19 }
        // All histories have median 72 bpm.
        offsets += [-1, 1] + shifts
        return offsets.enumerated().map { index, offset in
            let end = 30 * (index + 1)
            let receipt: Int? = index == 23 ? delay.map { end + $0 } : end + 2
            let motion = index == 20 && recentWalk ? 0.9 : 0.055
            return Window(end: end, received: receipt, pulse: 72 + offset, motion: motion, quality: 0.92)
        }
    }
}

let trials: [Pair] = [
    Pair(ordinary: "Overtime goal", shifts: [19, 21]),
    Pair(ordinary: "Relaxing in a chair", shifts: [-18, -17]),
    Pair(ordinary: "Another tense scene", shifts: [20, 19], history: .rise),
    Pair(ordinary: "Another rest", shifts: [-18, -19], history: .fall),
    Pair(ordinary: "Waiting for an announcement", shifts: [23, 25], history: .broad),
    Pair(ordinary: "Sudden noise", shifts: [20, 3]),
    Pair(ordinary: "Changing pace", shifts: [16, -18]),
    Pair(ordinary: "Reading", shifts: [1, -1]),
    Pair(ordinary: "Sitting down after stairs", shifts: [23, 22], recentWalk: true),
    Pair(ordinary: "Conversation", shifts: [14, 14])
]

func evaluate(_ samples: [Window], personal: Bool = true) -> Decision {
    if !personal { return Original.evaluate(Array(samples.suffix(4)), reference: 72) }
    var replay = WristBaselineReplay()
    var decision = Decision.unavailable
    for (index, sample) in samples.enumerated() {
        decision = replay.receive(sample)
        if index < 23 { precondition(decision == .unavailable) }
    }
    return decision
}

func checks() {
    let ordinary = trials[0].make(2)
    precondition(evaluate(ordinary) == .ask(receivedAt: 722))
    precondition(evaluate(trials[0].make(30)) == .ask(receivedAt: 750))
    for delay in [31, nil, -1] as [Int?] {
        precondition(evaluate(trials[0].make(delay)) == .unavailable)
    }
    // The same recent observations against another history can be familiar.
    var familiar = ordinary
    familiar[4].pulse = 92
    precondition(evaluate(familiar) == .noMatch)
    precondition(evaluate(familiar, personal: false) == .ask(receivedAt: 722))
    familiar[4].pulse = 88
    precondition(evaluate(familiar) == .ask(receivedAt: 722)) // exactly +3 above the previous peak
    familiar[4].pulse = 88.01
    precondition(evaluate(familiar) == .noMatch)
    for index in ordinary.indices {
        var bad = ordinary
        bad[index].quality = 0.79
        precondition(evaluate(bad) == .unavailable)
        bad = ordinary
        bad[index].received = nil
        precondition(evaluate(bad) == .unavailable)
        bad = ordinary
        bad[index].worn = false
        precondition(evaluate(bad) == .unavailable)
        bad = ordinary
        bad[index].motion = .nan
        precondition(evaluate(bad) == .unavailable)
        bad = ordinary
        bad[index].pulse = .infinity
        precondition(evaluate(bad) == .unavailable)
        var replay = WristBaselineReplay()
        for (i, w) in ordinary.enumerated() {
            precondition(replay.receive(w, charging: i == index) == .unavailable)
        }
    }
    var dirty = ordinary
    dirty[3].motion = 0.5
    precondition(evaluate(dirty) == .unavailable)
    var duplicate = ordinary
    duplicate.insert(duplicate[8], at: 9)
    precondition(evaluate(duplicate) == .unavailable)
    var gap = ordinary
    gap.remove(at: 17)
    gap.append(Window(end: 750, received: 751, pulse: 92, motion: 0.05))
    precondition(evaluate(gap) == .unavailable)
    var replay = WristBaselineReplay()
    let answers = (ordinary + ordinary).map { replay.receive($0) }
    precondition(answers.filter { $0 == .ask(receivedAt: 722) }.count == 1)

    for name in ["rise", "suspense", "fall", "late", "missing", "walk", "unknown"] {
        precondition(Original.watchDemo(name) == Original.example(name))
    }
    precondition(Original.watchDemo("personal-usual") == .noMatch)
    precondition(Original.watchDemo("personal-late") == .unavailable)
    for name in ["personal-shift", "personal-suspense"] {
        precondition(Original.watchDemo(name) == .ask(receivedAt: 722))
        var check = WristCheckIn()
        let now = ContinuousClock.now
        check.open(available: false, now: now)
        precondition(check.card == nil)
        check.open(available: true, now: now)
        let question = check.card!
        precondition(check.respond(.startTaps, from: question, available: true, now: now) == .none)
        precondition(check.respond(.close, from: question, available: true, now: now) == .none)
        precondition(check.card == nil)
        for action in [WristCheckIn.Action.yes, .unsure] {
            check.open(available: true, now: now)
            precondition(check.respond(action, from: check.card!, available: true, now: now) == .none)
            let offer = check.card!
            precondition(check.respond(.startTaps, from: offer, available: true, now: now) == .none)
            precondition(check.respond(.startTaps, from: offer, available: true, now: offer.startEnabled) == .startWristTaps)
            precondition(check.respond(.startTaps, from: offer, available: true, now: offer.startEnabled) == .none)
            check.open(available: true, now: now)
            let expiring = check.card!
            precondition(check.respond(action, from: expiring, available: true, now: expiring.deadline) == .none)
            precondition(check.card == nil)
        }
    }
}

checks()
print("rule,delay_s,pairs,evaluable,hits,misses,false_prompts,median_lag_s,false_per_scored_control_hour")
for personal in [false, true] {
    let rule = personal ? "personal" : "original"
    for delay in [2, 30, 31, nil] as [Int?] {
        var available = 0
        var lags = [Int]()
        var falsePrompts = 0
        for trial in trials {
            let change = trial.make(delay)
            let control = trial.make(delay)
            precondition(change == control)
            let candidate = evaluate(change, personal: personal)
            let ordinary = evaluate(control, personal: personal)
            precondition(candidate == ordinary, trial.ordinary)
            if candidate != .unavailable { available += 1 }
            if case let .ask(time) = candidate { lags.append(time - 660) }
            if case .ask = ordinary { falsePrompts += 1 }
        }
        let n = trials.count
        let median = lags.isEmpty ? "NA" : String(lags.sorted()[lags.count / 2])
        let receipt = delay.map(String.init) ?? "missing"
        print("\(rule),\(receipt),\(n),\(available),\(lags.count),\(n - lags.count),\(falsePrompts),\(median),\(falsePrompts * 60 / n)")
    }
}
