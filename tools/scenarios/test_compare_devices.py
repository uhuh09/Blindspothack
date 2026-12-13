"""Boundary checks and the three one-pair rejection experiments. No held-out inputs."""
import math
import unittest

from compare_devices import DAY, Label, Reading, Window, Trace, classify, confirm, day, replay, score, summarize


def row(end, pulse=86, angle=66, wrist=.06, motion=.08):
    readings = [Reading(v, end, .95) for v in (pulse, wrist, motion, angle)]
    return Window(end, *readings, end)


def extension(rows, name):
    """Cheapest rejection test only. Check one exact candidate sequence."""
    windows = 12 if name == "sequence" else 2
    if len(rows) != windows or any(b.end - a.end != 30 for a, b in zip(rows, rows[1:])):
        return None
    a, b = rows[-2:]
    result = replay(70, [a, b])
    if name == "rise":
        return next(iter(result["watch"].offers), None) if b.pulse.value - a.pulse.value >= 5 else None
    if name == "angle":
        return next(iter(result["phone"].offers), None) if a.angle.value - b.angle.value >= 8 else None
    if name != "sequence":
        raise ValueError(name)
    for w in rows[:-2]:
        good = classify(w, 70)
        if good[-1][0] is None or not good[-2][1] or abs(w.pulse.value - 70) > 8:
            return None
    return next(iter(result["combined"].offers), None)


class Counterexamples(unittest.TestCase):
    def twins(self, name, rows, onset, when):
        for label in (Label(onset, onset + 200), None):
            receipt = extension(rows, name)
            self.assertEqual(receipt, when)
            t = Trace()
            t.offers = [receipt]
            outcome = score(t, label)
            self.assertEqual(outcome["forecast"], int(label is not None))
            self.assertEqual(outcome["false"], int(label is None))
        bad = rows[0]._replace(pulse=Reading(70, 61, .95), motion=Reading(.08, 61, .95))
        self.assertIsNone(extension([bad] + rows[1:], name))

    def test_rising_pulse_suspense_twin(self):
        self.twins("rise", [row(30), row(60, 91)], 120, 60)
        self.assertIsNone(extension([row(30, 91), row(60)], "rise"))

    def test_reader_rests_arm_twin(self):
        self.twins("angle", [row(30), row(60, angle=55, motion=.05)], 100, 60)
        self.assertIsNone(extension([row(30), row(60)], "angle"))

    def test_still_first_ordinary_call_twin(self):
        warmup = [row(i * 30, 70) for i in range(1, 11)]
        end = [row(330), row(360, 91)]
        self.twins("sequence", warmup + end, 420, 360)
        self.assertIsNone(extension(warmup[:-1] + [row(300, 70, motion=.8)] + end, "sequence"))
        self.assertIsNone(extension(warmup[1:] + end, "sequence"))


class Protocol(unittest.TestCase):
    def test_actual_arrival_and_transfer(self):
        x = row(60)._replace(motion=Reading(.11, 76, .8), transfer=90)
        y = replay(70, [row(30), x])
        for rule, t in (("pulse", 60), ("phone", 76), ("combined", 90)):
            self.assertEqual(y[rule].offers, [t])
        self.assertEqual(score(y["combined"], Label(90, 100))["at_or_after"], 1)
        self.assertEqual(score(y["combined"], Label(50, 89))["hit"], 0)
        for t in (None, 59, 91, math.nan):
            self.assertEqual(replay(70, [row(30), x._replace(transfer=t)])["combined"].offers, [])

    def test_missing_stale_future_unreliable_break_the_chain(self):
        for r in (None, Reading(90, 59, 1), Reading(90, 91, 1), Reading(90, None, .95),
                  Reading(90, 60, .79), Reading(90, 60, 1.01), Reading(math.inf, 60, .9),
                  Reading(241, 60, .9), Reading(math.nan, 60, 1)):
            w = row(60)._replace(pulse=r)
            track = replay(70, [row(30), w, row(90), row(120)])
            self.assertEqual(track["watch"].eligible, [120])
            self.assertEqual(track["combined"].offers, [120])
            self.assertEqual(track["phone"].offers, [60])
        self.assertEqual(replay(70, [row(30), row(90)])["pulse"].offers, [])

    def test_clock_bounds(self):
        for t, valid in ((19, 0), (20, 1), (170, 1), (171, 1), (199, 1), (200, 1), (320, 1), (321, 0)):
            a = Trace()
            a.offers = [t]
            r = score(a, Label(200, 400))
            self.assertEqual(r["hit"], valid)
            self.assertEqual(r["forecast"], int(20 <= t <= 170))
            self.assertEqual(r["short_lead"], int(171 <= t <= 199))
            self.assertEqual(r["at_or_after"], int(200 <= t <= 320))
        a.offers = [65, 66]
        self.assertEqual(score(a, Label(40, 65))["false"], 1)
        a.offers = [66]
        self.assertEqual(score(a, Label(40, 65))["miss"], 1)
        a.offers = [60, 61]
        self.assertEqual(score(a, Label(40, 65))["false"], 1)
        self.assertFalse(replay(70, [row(DAY - 30), row(DAY)])["watch"].eligible)

    def test_cap_and_cooldown(self):
        t = replay(70, [row(i) for i in range(30, 4001, 30) if i not in (90, 1800, 3720)])["watch"]
        self.assertEqual(len(t.runs), 4)
        self.assertEqual(t.offers, [60, 1860])
        self.assertEqual(len(replay(70, [row(i) for i in range(30, 6000, 30)])["watch"].offers), 1)

    def test_no_backdating_and_no_double_confirmation(self):
        s = [row(i) for i in range(30, 301, 30)]
        s[3] = row(120, motion=.9)
        t = replay(70, s)
        self.assertEqual(len(t["combined"].runs), 2)
        self.assertEqual(confirm(t["watch"], t["combined"]), 1)
        s[0] = s[0]._replace(pulse=Reading(90, 60, .9), transfer=55)
        self.assertEqual(replay(70, s)["combined"].offers, [90])

    def test_denominators(self):
        t = replay(70, [row(30), row(60)])["phone"]
        rows = [dict(case=k, **score(t, label)) for k, label in (
            ("conversation", Label(50, 90)), ("ordinary-twin", None), ("undated", None))]
        results = summarize(rows)
        self.assertEqual(results["days"], 2)
        self.assertEqual(results["coverage"], 1/2880)
        self.assertEqual(results["false_day"], .5)
        self.assertEqual(results["control_false_day"], 1)
        self.assertEqual(results["uncertain_offers"], 1)
        self.assertFalse(results["passes"])

    def test_design(self):
        ref, a = day(901, "conversation", False)
        self.assertEqual((ref, a), day(901, "ordinary-twin", False))
        _, b = day(901, "conversation", True)
        for x, y in zip(a, b):
            self.assertEqual([s.value for s in x[1:5]], [s.value for s in y[1:5]])
        self.assertNotEqual(a, b)
        self.assertEqual(len(a), 2880)


if __name__ == "__main__":
    unittest.main()
