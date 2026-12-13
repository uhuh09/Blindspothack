"""Round 01 U4. Invented calls only. Compare a tighter deadline with the original.

Use four new profiles crossed with four schedules. Each has a matched everyday
call. Signals and timing are identical within a pair. Keep every miss. Require
at least eight of 16 scripted changes, no ordinary offers and median decision
lag at most 30 seconds from the second window end. No app or sensor inputs.
"""
from dataclasses import replace
from itertools import product
from statistics import median
import unittest

from compare_call_checks import decide
from test_call_pair import Sample

# Illustrative 30 s deadline from the U4 review. The original uses 60 s.
DEADLINE = 30
# Each row gives the pulse and motion in the first and second windows.
PROFILES = (
    ((86, 0.05), (91, 0.06)),
    ((88, 0.12), (86, 0.11)),
    ((89, 0.05), (92, 0.14)),
    ((85, 0.06), (91, 0.07)),
)
DELAYS = ((0, 0), (30, 30), (75, 0), (0, None))


def screen(samples, checks):
    if any(s.delay is None or s.delay < 0 or s.pulse is None for s in samples):
        return False, None
    if checks == 3 and any(s.delay > DEADLINE for s in samples):
        return False, None
    return decide(samples, checks)


def results(checks):
    hits, false_offers, available, lags = 0, 0, 0, []
    for profile, delays in product(PROFILES, DELAYS):
        pair = tuple(
            Sample(end, pulse if delay is not None else None, delay, motion, 70)
            for end, (pulse, motion), delay in zip((30, 60), profile, delays)
        )
        usable, change = screen(pair, checks)
        _, ordinary = screen(tuple(replace(s) for s in pair), checks)
        available += usable
        false_offers += ordinary is not None
        if change is not None:
            hits += 1
            lags.append(change - pair[-1].end)
    count = len(PROFILES) * len(DELAYS)
    return hits, count - hits, false_offers, available, median(lags) if lags else None


class CallReceiptTest(unittest.TestCase):
    def test_tightening_receipt_does_not_separate_matched_calls(self):
        self.assertEqual(results(1), (9, 7, 9, 12, 30))
        self.assertEqual(results(2), (6, 10, 6, 12, 30))
        self.assertEqual(results(3), (4, 12, 4, 8, 15))

    def test_decision_waits_for_receipt_and_deadline_is_inclusive(self):
        a, b = Sample(30, 86, 0), Sample(60, 89, 30)
        self.assertEqual(screen((a, b), 3), (True, 90))
        for delay in (31, 75, None, -1):
            self.assertEqual(screen((a, replace(b, delay=delay)), 3), (False, None))
        self.assertEqual(decide((a, replace(b, delay=31)), 3), (True, 91))

    def test_a_batch_cannot_retroactively_trigger_a_timely_offer(self):
        # Both windows arrive at 105 s. The first is stale even though the last is newer.
        a, b = Sample(30, 90, 75), Sample(60, 91, 45)
        self.assertEqual(screen((a, b), 2), (True, 105))
        self.assertEqual(screen((a, b), 3), (False, None))
        self.assertEqual(screen((a, replace(b, delay=0)), 3), (False, None))


if __name__ == "__main__":
    unittest.main()
