/// The Watch follows the phone's latest schedule, or a deliberate wrist-only start.
/// Keep message ordering and cue delivery independent of WatchKit and its timers.
struct WristPlayback {
    private(set) var state = Snapshot()
    private(set) var elapsed = 0.0
    private(set) var lastRemote = 0.0
    private(set) var awaitingEnd = false
    private var cursor = CueCursor(CuePlan())

    // A connectivity change cannot turn an already displayed local action into phone audio.
    enum StartChoice {
        case wristOnly, paired
        enum Action { case localTaps, requestPhone, unavailable }

        func resolve(online: Bool) -> Action {
            switch self {
            case .wristOnly: return .localTaps
            case .paired: return online ? .requestPhone : .unavailable
            }
        }
    }

    func permits(_ action: Request, from shown: Snapshot) -> Bool {
        guard shown.permits(action), state.permits(action) else { return false }
        if action == .stop, let exercise = shown.sessionRevision {
            return state.sessionRevision == exercise
        }
        return shown.revision == state.revision
    }

    var retryRevision: Double? {
        guard awaitingEnd, state.permits(.start) else { return nil }
        return lastRemote
    }

    func idleChoice(online: Bool) -> StartChoice {
        online && !awaitingEnd ? .paired : .wristOnly
    }

    mutating func endRemote() {
        awaitingEnd = true
        state = Snapshot()
        elapsed = 0
    }

    mutating func accept(_ incoming: Snapshot, now: Double) -> Bool {
        guard incoming.revision > lastRemote else { return false }
        if awaitingEnd && (incoming.state == .playing || incoming.state == .paused) {
            // A delayed Next reply can be newer than the last update we saw.
            // Only a new session can supersede End without an intervening idle update.
            guard let start = incoming.sessionRevision, start > lastRemote, start <= incoming.revision else {
                return false
            }
        }
        lastRemote = incoming.revision
        awaitingEnd = false
        let expired = incoming.state == .playing && incoming.position(now:now) >= incoming.plan.length
        let continuing = incoming.cueRevision != nil && incoming.cueRevision == state.cueRevision
        load(expired ? Snapshot() : incoming, now:now, resuming:continuing)
        return true
    }

    mutating func load(_ next: Snapshot, now: Double, resuming: Bool = false) {
        cursor = CueCursor(next.plan, from:next.offset, resuming:resuming ? cursor : nil)
        state = next
        elapsed = next.position(now:now)
    }

    mutating func tick(now: Double) -> Cue? {
        guard state.state == .playing else { return nil }
        elapsed = state.position(now:now)
        // Position is clamped to the seek offset during the scheduled lead-in.
        // Older phone snapshots cannot distinguish Silent from a tap schedule.
        guard now >= state.origin, elapsed < state.plan.length, state.wristTaps == true else { return nil }
        // Subtracting two epoch timestamps can move the exact 150 ms cutoff
        // just past its deadline. Correct only within one clock increment.
        let millisecond = (elapsed * 1000).rounded() / 1000
        let position = abs(elapsed - millisecond) <= now.ulp ? millisecond : elapsed
        return cursor.take(at:position)
    }
}
