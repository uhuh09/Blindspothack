# Cove comparison plan, round 1

Frozen before scoring on December 13, 2026. This tests software on invented data. A label is the time chosen by the scenario author for a change in symptoms, independent of the detector. There are no participant observations or validated medical thresholds.

## What would justify another experiment?

* The original engineering target is at least half of all timed changes detected in time, with zero false offers observed. Require at least 80% of monitored time evaluable too. Apply all three to **each** delivery schedule. These are deliberately strict prototype gates, not acceptable clinical error rates.
* Require the combination to cut false offers per day by at least half versus the better single device while losing at most five percentage points of recall, ten points of data coverage and 30 seconds in median paired latency. Compare with both devices separately. No improvement is established if the reference has zero false offers, there are no paired hits or the comparison only wins by staying silent.
* Manual access stays available regardless of results. Real automation would separately require voluntary validation with independently recorded onset and harms, qualified clinical and ethics review, demonstrated benefit, acceptable burden and separate explicit opt-in.

## Same cases and clock for every rule

Use fixed 30-second, non-overlapping windows. The simulator supplies a known personal reference pulse measured earlier. This favors pulse methods. All channels use seconds from the start of a synthetic day. Each sample has its own receipt time. Reject missing, implausible, low-quality, future or over-30-second-old data. Require two consecutive complete windows for the same rule, no forward filling. At a drop, start over. A candidate can first be available when the **last required** sample has reached that device. For the combined rule include Watch-to-phone transfer. No user input, case name, seed, future sample, symptom label or onset time reaches a rule.

| Rule | Required observations in both windows |
|---|---|
| Manual reference | No automatic offers. Manual starts are outside detector scoring. |
| Simple baseline | Pulse at least 15 beats/minute above the earlier reference. |
| Single signal controls | Test low wrist motion, low phone motion and upright phone angle separately. |
| Watch only | Pulse rise plus low wrist motion. |
| iPhone only | Low phone motion plus upright angle. A stand can mimic both. |
| Combined | Watch and iPhone rules true in the same windows, received by the phone. |

Low motion means gravity-free acceleration RMS at most 0.12 m/s². Upright means a 35–85° angle from horizontal. Quality must reach 0.8. These values are engineering choices. Neither motion nor angle demonstrates attention. Report raw confirmation among qualifying runs before throttling, including how many false runs survive. Simulate a 30-minute minimum interval and at most two offers per day per rule. A continuous positive run can produce only one offer.

Each scenario contributes a full 24-hour synthetic day per profile, including gaps, charging, background, ordinary activity and sleep. Compare an optimistic frequent-delivery schedule with a sparse, delayed schedule against the same underlying samples and labels. Both are stress assumptions, not estimates of Apple sampling, battery drain or system availability. Keep at least one paired everyday control with byte-for-byte identical observations to a timed event. Include continued conversation, no observable change, brief change, an earlier pattern, post-exercise recovery, absent devices, delayed transfer, an ambiguous onset and charging. Keep unresolved timing separate. Use 16 fresh paired profiles per scenario with seeds 61001–61016 for the final test. Use unrelated seeds for development. Do not tune on the final set. If a rule changes, freeze a new version and score fresh profiles.

## Counting outcomes

* One timed event per positive day. Give at most one credit for the first offer from 180 seconds before onset through the earlier of the event end or 120 seconds after onset. Only a lead of 30–180 seconds counts as a forecast. Report shorter leads separately from detections at or after onset. These are relative to an independent scripted label only.
* Every missed, suppressed, brief or unobservable timed event stays in the denominator. Count early out-of-window, late, duplicate and control offers as false. Report false offers per scheduled 24 hours including gaps, and the rate on control-only days. Report uncertain-onset days and offers separately, outside these denominators.
* Coverage is the fraction of scheduled decisions with the required pair of fresh, reliable windows, before any rate limit. Also report events with any eligible decision in the matching interval. Delays use receipt, never backdated collection time. Include timing ranges and paired confirmation costs. Report how many control patterns passed each second check, including indistinguishable inputs. Cases sharing a seed are dependent.
* An independent reviewer checks the data split, rejection of late inputs, scoring boundaries, denominators, cases and findings. Record any deviation here and keep original results labeled. No new entitlements or live sensing.
