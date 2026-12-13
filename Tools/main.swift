import Foundation

// Seeded, synthetic delivery conditions. No human or health data.
struct Generator {
    var state: UInt64 = 0xc0fe
    mutating func sample(_ range: ClosedRange<Double>) -> Double {
        state = state &* 6364136223846793005 &+ 1442695040888963407
        let r = Double(state >> 11) / 9007199254740992
        return range.lowerBound + r * (range.upperBound-range.lowerBound)
    }
}
struct Stats {
    var gaps: [Double] = []
    var complete = 0
    var expected = 0
    var within100 = 0
    mutating func record(_ times:[Double], expected count:Int) {
        precondition(times.count <= count)
        if times.count == count { complete += 1 }
        expected += count
        gaps += times
        within100 += times.filter { $0 <= 0.10 }.count
    }
    func row(_ scenario:String, _ approach:String, _ n:Int) -> String {
        let s = gaps.sorted()
        let p95 = s.isEmpty ? "" : String(format:"%.1f",1000*s[Int(ceil(Double(s.count)*0.95))-1])
        return "\(scenario),\(approach),\(n),\(complete),\(expected),\(gaps.count),\(within100),\(p95)"
    }
}

// A wrist runs its own 40 ms timer with 0...12 ms added jitter on each poll.
// The shared code chooses whether to fire, drop an expired cue, or wait.
func replay(plan:CuePlan, lead:Double, delay:Double, skew:Double, random:Generator) -> [Double] {
    var clock = random
    var cursor = CueCursor(plan)
    let state = Snapshot(state:.playing,plan:plan,origin:lead)
    var actual = delay
    var gaps: [Double] = []
    var last = -1.0
    while actual+skew < lead+plan.length {
        if let cue = cursor.take(at:state.position(now:actual+skew)) {
            precondition(cue.at > last)
            last = cue.at
            gaps.append(abs(actual-lead-cue.at))
        }
        actual += clock.sample(0.040...0.052)
    }
    return gaps
}

let sessions = 1200
var generator = Generator()
print("scenario,method,sessions,all_cues_received,planned_cues,received_cues,within_100ms,p95_abs_ms_received")
for (name,range) in [("prompt",0.02...0.35),("slow",0.35...1.80),("severe",1.8...3.5)] {
    var individual = Stats(), short = Stats(), buffered = Stats(), wake = Stats()
    for i in 0..<sessions {
        let plan = CuePlan(duration:[30,90,180][i%3])
        let delay = generator.sample(range)
        let skew = generator.sample(-0.03...0.03)
        let seed = generator
        let targets = plan.cues
        // Naive comparison always plays each message at receipt, even when late.
        let relayed = targets.map { _ in generator.sample(range) }
        individual.record(relayed,expected:targets.count)
        short.record(replay(plan:plan,lead:Snapshot.lead,delay:delay,skew:skew,random:seed),expected:targets.count)
        buffered.record(replay(plan:plan,lead:Snapshot.pairedLead,delay:delay,skew:skew,random:seed),expected:targets.count)
        wake.record(replay(plan:plan,lead:Snapshot.wakeLead,delay:delay,skew:skew,random:seed),expected:targets.count)
    }
    print(individual.row(name,"one_message_per_cue",sessions))
    print(short.row(name,"shared_0.6s",sessions))
    print(buffered.row(name,"shared_1.6s",sessions))
    print(wake.row(name,"shared_2.6s",sessions))
}
