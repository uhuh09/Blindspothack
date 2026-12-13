"""Round 01 U4 counterexample only. No app imports, device inputs or study profiles.

Freeze before scoring: a pulse rise of 8 from 78 in both windows, then
add a still upright phone, then require receipt within 60 seconds. The last
check is data freshness, not a third symptom. The proposed target is at least
half of scripted changes and no ordinary offers. Keep every miss in the total.

Each pair has a one-minute scripted change and a separate, ordinary one-minute
call with identical inputs. Both finish before all delayed receipts necessarily
arrive. Count a candidate on a control as false even if it arrives late. The
16 minutes of control observations exclude waiting for transfers. Each call
is independent. No action, prompt or sound is sent.
"""

from itertools import product
from statistics import median

from test_call_pair import Sample, candidate_time

# New examples kept separate from the seven development checks.
# (pulse, motion, angle) at the ends of windows one and two.
PROFILES = (
    ((88, 0.04, 66), (89, 0.09, 68)),
    ((93, 0.12, 42), (91, 0.03, 49)),
    ((87, 0.06, 63), (90, 0.24, 51)),
    ((83, 0.10, 71), (85, 0.08, 72)),
)
# On time, out of order, too old, or missing. No filling from future readings.
DELAYS = ((3, 9), (58, 4), (13, 74), (None, 7))


def decide(samples, checks):
    """Return evaluability and the earliest possible decision time from start."""
    if any(s.delay is None or s.pulse is None for s in samples):
        return False, None
    if checks == 3:
        if any(s.delay > 60 for s in samples):
            return False, None
        return True, candidate_time(*samples)
    if any(s.pulse < 86 for s in samples):
        return True, None
    if checks == 2 and any(not (0 <= s.motion <= 0.12 and 35 <= s.angle <= 85) for s in samples):
        return True, None
    return True, max(s.end + s.delay for s in samples)


def evaluate(checks):
    offers = []
    false_offers = evaluable = total = 0
    for profile, delays in product(PROFILES, DELAYS):
        samples = tuple(
            Sample(end, pulse if delay is not None else None, delay, motion, angle)
            for end, (pulse, motion, angle), delay in zip((30, 60), profile, delays)
        )
        # Labels are attached only after both independently evaluated decisions.
        change = decide(samples, checks)
        control = decide(samples, checks)
        assert change == control
        if checks == 3:
            assert change[1] == candidate_time(*samples)
        total += 1
        evaluable += int(change[0])
        false_offers += int(control[1] is not None)
        if change[1] is not None:
            assert change[0]
            assert change[1] == max(s.end + s.delay for s in samples)
            offers.append(change[1])
    assert total == 16
    return (
        checks, len(offers), total - len(offers), false_offers,
        false_offers * 60 / total, evaluable, total - evaluable,
        median(offers) if offers else None, len(offers) * 2 >= total and false_offers == 0,
    )


if __name__ == "__main__":
    print("checks,hits,misses,false_offers,false_per_control_hour,evaluable,abstained,median_seconds,meets_target")
    for count in (1, 2, 3):
        print(*evaluate(count), sep=",")
