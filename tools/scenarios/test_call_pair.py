"""Small, invented U4 examples. No device input, production imports or study seeds.

This checks the proposed call example only. It does not score the separate
comparison protocol or the Android replay. Window ends and delays are seconds.
"""

import unittest
from dataclasses import dataclass, replace
from typing import Optional


@dataclass(frozen=True)
class Sample:
    end: int
    pulse: Optional[int]
    delay: Optional[int]
    motion: float = 0.08
    angle: int = 70


def candidate_time(first: Sample, second: Sample, baseline: int = 78) -> Optional[int]:
    """Check a single pair. A scripted label is never available to the rule."""
    if second.end - first.end != 30:
        return None
    received = []
    for sample in (first, second):
        if sample.pulse is None or sample.pulse - baseline < 8:
            return None
        if not (0 <= sample.motion <= 0.12 and 35 <= sample.angle <= 85):
            return None
        if sample.delay is None or not 0 <= sample.delay <= 60:
            return None
        received.append(sample.end + sample.delay)
    return max(received)


class CallPairTest(unittest.TestCase):
    def setUp(self):
        self.first = Sample(30, 86, 5)
        self.second = Sample(60, 87, 8)

    def test_six_beat_rise_does_not_meet_eight(self):
        self.assertIsNone(candidate_time(Sample(30, 81, 1), Sample(60, 84, 1)))

    def test_one_qualifying_window_is_insufficient(self):
        self.assertIsNone(candidate_time(replace(self.first, pulse=85), self.second))

    def test_absent_late_or_future_reading_breaks_the_pair(self):
        for update in (dict(pulse=None), dict(delay=None), dict(delay=61), dict(delay=-1)):
            with self.subTest(update=update):
                altered = replace(self.first, **update)
                self.assertIsNone(candidate_time(altered, self.second))

    def test_requires_consecutive_windows(self):
        for end in (30, 59, 90):
            self.assertIsNone(candidate_time(self.first, replace(self.second, end=end)))

    def test_overlap_with_everyday_activity(self):
        # Both calls have the same observations. Score their different labels
        # only after computing whether the rule produced a candidate.
        calls = [(True, self.first, self.second), (False, self.first, self.second)]
        decisions = [(label, candidate_time(a, b)) for label, a, b in calls]
        self.assertEqual(decisions, [(True, 68), (False, 68)])

    def test_last_receipt_controls_timing_even_if_out_of_order(self):
        self.assertEqual(candidate_time(replace(self.first, delay=60), self.second), 90)

    def test_motion_or_angle_can_veto(self):
        for update in (dict(motion=0.13), dict(angle=20), dict(angle=90)):
            self.assertIsNone(candidate_time(self.first, replace(self.second, **update)))


if __name__ == "__main__":
    unittest.main()
