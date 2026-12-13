#!/usr/bin/env python3
"""Offline, deterministic software stress test. All observations and labels are invented."""
import argparse
import csv
import math
import random
from pathlib import Path
from statistics import median
from typing import NamedTuple, Optional

DAY = 86400
WIDTH = 30
N = DAY // WIDTH
TIMED = ("conversation", "earlier", "no-change", "brief", "absent-phone", "charging", "late-transfer")
CONTROLS = ("ordinary-twin", "recovery", "propped", "routine")
CASES = (*TIMED, *CONTROLS, "undated")
RULES = ("pulse", "wrist", "motion", "angle", "watch", "phone", "combined")
CONFIRM = (("pulse", "watch"), ("wrist", "watch"), ("motion", "phone"),
           ("angle", "phone"), ("watch", "combined"), ("phone", "combined"))
BOUNDS = ((25, 240), (0, 40), (0, 40), (0, 90))


class Reading(NamedTuple):
    value: float
    receipt: Optional[int]
    quality: float


class Window(NamedTuple):
    end: int
    pulse: Reading
    wrist: Reading
    motion: Reading
    angle: Reading
    transfer: Optional[int]


class Label(NamedTuple):
    onset: int
    end: int

    def matches(self, t):
        return self.onset - 180 <= t <= min(self.onset + 120, self.end)


def script(seed, case):
    # The scenario author sets the clock before a separate process makes observations.
    clock = random.Random(100000 + seed)
    onset = clock.randrange(12 * 3600, 15 * 3600)
    length = 25 if case == "brief" else clock.randrange(150, 361)
    return Label(onset, onset + length) if case in TIMED else None


def day(seed, case, sparse):
    """Changes in delivery never change values. Labels are not inputs to replay()."""
    if case not in CASES:
        raise ValueError(case)
    clock = random.Random(100000 + seed)
    anchor = clock.randrange(12 * 3600, 15 * 3600) // WIDTH
    profile = random.Random(seed)
    ref, rise = profile.randint(58, 82), profile.randint(13, 24)
    reading = profile.randrange(17 * 120, 20 * 120)
    exercise = profile.randrange(8 * 120, 10 * 120)
    duration = profile.randint(5, 10)
    window0 = anchor - 4 if case == "earlier" else anchor
    stream = []
    arrival = random.Random(200000 + seed)
    for i in range(N):
        end = (i + 1) * WIDTH
        pulse = ref + profile.randint(-4, 4)
        wrist, motion, angle = .35, .29, 16
        if i < 6 * 120 or i >= 22 * 120:
            pulse, wrist, motion, angle = ref - 6, .03, .01, 1
        elif exercise <= i < exercise + 8:
            pulse, wrist, motion, angle = ref + 27, 1.8, 1.5, 78
        elif reading <= i < reading + 16:
            wrist, motion, angle = .09, .06, 61
        j = i - window0
        if 0 <= j < (1 if case == "brief" else duration):
            if case in ("conversation", "ordinary-twin", "earlier", "brief",
                        "absent-phone", "charging", "late-transfer", "undated"):
                pulse, wrist, motion, angle = ref + rise + j % 3, .06, .08, 70
            elif case == "recovery":
                pulse, wrist, motion, angle = ref + 25 - 2 * j, .09, .05, 48
            elif case == "propped":
                motion, angle = .01, 72
        if case == "recovery" and -6 <= j < 0:
            pulse, wrist, motion = ref + 30, 1.7, 1.2
        if case == "undated" and i % 470 < 4:
            pulse, wrist = ref + 19, .05
        offline_watch = 780 <= i < 870 or (case == "charging" and -10 <= j <= 15)
        offline_phone = 1250 <= i < 1280 or (case == "absent-phone" and -10 <= j <= 15)
        samples = []
        for k, value in enumerate((pulse, wrist, motion, angle)):
            lag, dropout, quality = arrival.random(), arrival.random(), arrival.random()
            lag = int(lag * ((65 if k == 0 else 39) if sparse else 6))
            lost = dropout < ((.35 if k == 0 else .12) if sparse else 0)
            lost |= offline_watch if k < 2 else offline_phone
            samples.append(Reading(value, None if lost else end + lag, .55 if quality < .008 else .95))
        transfer_lag = (5 + int(arrival.random() * 41) if sparse else 1 + int(arrival.random() * 6))
        if case == "late-transfer" and -10 <= j <= 15:
            transfer_lag = 90
        watch = [s.receipt for s in samples[:2]]
        transfer = None if None in watch or offline_phone else max(watch) + transfer_lag
        stream.append(Window(end, *samples, transfer))
    return ref, stream


def valid(sample, end, bounds):
    return (sample is not None and sample.receipt is not None
            and end <= sample.receipt <= end + WIDTH and sample.receipt < DAY
            and .8 <= sample.quality <= 1 and bounds[0] <= sample.value <= bounds[1])


def classify(w, ref):
    """Each pair is (first time data were available, passes). None breaks the run."""
    fresh = [valid(s, w.end, bounds) for s, bounds in zip(w[1:5], BOUNDS)]
    fresh[0] &= 25 <= ref <= 240
    thresholds = (fresh[0] and w.pulse.value >= ref + 15,
                  fresh[1] and w.wrist.value <= .12,
                  fresh[2] and w.motion.value <= .12,
                  fresh[3] and 35 <= w.angle.value <= 85)
    singles = [(s.receipt, ok) if good else (None, False)
               for good, s, ok in zip(fresh, w[1:5], thresholds)]
    watch = max(w.pulse.receipt, w.wrist.receipt) if all(fresh[:2]) else None
    phone = max(w.motion.receipt, w.angle.receipt) if all(fresh[2:]) else None
    both = None
    if (watch is not None and phone is not None and w.transfer is not None
            and watch <= w.transfer <= w.end + WIDTH and w.transfer < DAY):
        both = max(w.transfer, phone)
    return singles + [(watch, all(thresholds[:2])), (phone, all(thresholds[2:])),
                      (both, both is not None and all(thresholds))]


class Run(NamedTuple):
    first: int  # window end for the first qualifying pair
    last: int
    receipt: int


class Trace:
    def __init__(self):
        self.eligible = []
        self.runs = []
        self.offers = []
        self.previous = None

    def observe(self, end, receipt, positive):
        if receipt is not None and self.previous is not None and self.previous[0] + WIDTH == end:
            when = max(self.previous[1], receipt)
            self.eligible.append(when)
            if positive and self.previous[2]:
                if self.runs and self.runs[-1].last == end - WIDTH:
                    prior = self.runs[-1]
                    self.runs[-1] = Run(prior.first, end, prior.receipt)
                else:
                    self.runs.append(Run(end, end, when))
                    if len(self.offers) < 2 and (not self.offers or when - self.offers[-1] >= 1800):
                        self.offers.append(when)
        self.previous = (end, receipt, positive) if receipt is not None else None


def replay(reference, stream):
    traces = {name: Trace() for name in (*RULES, "manual")}
    last = 0
    for w in stream:
        if not last < w.end <= DAY or w.end % WIDTH:
            raise ValueError("Expected strictly increasing window ends on the 30 s grid")
        last = w.end
        for name, (receipt, positive) in zip(RULES, classify(w, reference)):
            traces[name].observe(w.end, receipt, positive)
    return traces


def confirm(parent, child):
    return sum(any(a.first <= b.first <= a.last for b in child.runs) for a in parent.runs)


def score(trace, label):
    hit = next((t for t in trace.offers if label and label.matches(t)), None)
    delay = hit - label.onset if hit is not None else None
    return dict(available=len(trace.eligible), any_at_event=int(bool(label and any(
        label.matches(t) for t in trace.eligible))), raw_runs=len(trace.runs),
        offers=len(trace.offers), offer_seconds=" ".join(map(str, trace.offers)),
        hit=int(hit is not None), miss=int(label is not None and hit is None),
        forecast=int(delay is not None and -180 <= delay <= -30),
        short_lead=int(delay is not None and -30 < delay < 0),
        at_or_after=int(delay is not None and delay >= 0),
        delay_s=delay, false=len(trace.offers) - int(hit is not None))


def summarize(rows):
    known = [r for r in rows if r["case"] != "undated"]
    controls = [r for r in known if r["case"] in CONTROLS]
    uncertain = [r for r in rows if r["case"] == "undated"]
    totals = {key: sum(r[key] for r in known) for key in (
        "hit", "miss", "forecast", "short_lead", "at_or_after", "false", "available",
        "any_at_event", "raw_runs", "offers")}
    events = totals["hit"] + totals["miss"]
    delays = [r["delay_s"] for r in known if r["hit"]]
    coverage = totals["available"] / (N * len(known)) if known else None
    recall = totals["hit"] / events if events else None
    return dict(**totals, days=len(known), events=events, recall=recall, coverage=coverage,
                false_day=totals["false"] / len(known) if known else None,
                control_days=len(controls), control_false=sum(r["false"] for r in controls),
                control_false_day=sum(r["false"] for r in controls) / len(controls) if controls else None,
                min_s=min(delays, default=None), median_s=median(delays) if delays else None,
                max_s=max(delays, default=None), uncertain_days=len(uncertain),
                uncertain_offers=sum(r["offers"] for r in uncertain),
                passes=bool(events and recall >= .5 and not totals["false"] and coverage >= .8))


def output(path, records):
    with path.open("w", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=records[0].keys(), lineterminator="\n")
        writer.writeheader()
        writer.writerows(records)


def compare(seeds, folder):
    rows, by_case, checks, summary, costs = [], [], [], [], []
    for schedule in ("frequent", "sparse"):
        confirmations = {}
        for seed in seeds:
            for case in CASES:
                ref, stream = day(seed, case, schedule == "sparse")
                if case == "conversation":
                    twin = stream
                elif case == "ordinary-twin":
                    assert stream == twin
                traces = replay(ref, stream)
                label = script(seed, case)
                for name, trace in traces.items():
                    rows.append(dict(schedule=schedule, seed=seed, case=case, rule=name,
                                     onset=label.onset if label else None, end=label.end if label else None,
                                     **score(trace, label)))
                if case != "undated":
                    for a, b in CONFIRM:
                        key = (a, b, "control" if case in CONTROLS else "timed")
                        count = confirmations.setdefault(key, [0, 0])
                        count[0] += len(traces[a].runs)
                        count[1] += confirm(traces[a], traces[b])
        for (a, b, cohort), (raw, kept) in confirmations.items():
            checks.append(dict(schedule=schedule, parent=a, child=b, cohort=cohort,
                               parent_runs=raw, confirmed=kept))
        results, paired = {}, {}
        for name in (*RULES, "manual"):
            subset = [r for r in rows if r["schedule"] == schedule and r["rule"] == name]
            results[name] = summarize(subset)
            summary.append(dict(schedule=schedule, rule=name, **results[name]))
            paired[name] = {(r["case"], r["seed"]): r["delay_s"] for r in subset if r["hit"]}
            for case in CASES:
                by_case.append(dict(schedule=schedule, rule=name, case=case,
                                    **summarize([r for r in subset if r["case"] == case])))
        combined = results["combined"]
        for name in ("watch", "phone"):
            base = results[name]
            shifts = [delay - paired[name][k] for k, delay in paired["combined"].items() if k in paired[name]]
            saved = 1 - combined["false_day"] / base["false_day"] if base["false"] else None
            recall_loss = base["recall"] - combined["recall"]
            cover_loss = base["coverage"] - combined["coverage"]
            extra = median(shifts) if shifts else None
            relative = (saved is not None and saved >= .5 and recall_loss <= .05 and cover_loss <= .1
                        and extra is not None and extra <= 30)
            costs.append(dict(schedule=schedule, reference=name, paired_hits=len(shifts),
                              median_extra_s=extra, relative_false_reduction=saved,
                              recall_loss_pp=100 * recall_loss, coverage_loss_pp=100 * cover_loss,
                              relative_pass=relative, all_pass=combined["passes"] and relative))
    folder.mkdir(exist_ok=True, parents=True)
    for name, records in (("profiles", rows), ("scenarios", by_case), ("summary", summary),
                          ("confirmation", checks), ("costs", costs)):
        output(folder / (name + ".csv"), records)
    print((folder / "summary.csv").read_text())


if __name__ == "__main__":
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument("--output", type=Path, required=True)
    args.add_argument("--final", action="store_true", help="Frozen evaluation only. Default is development.")
    opt = args.parse_args()
    compare(range(61001, 61017) if opt.final else (901, 902), opt.output)
