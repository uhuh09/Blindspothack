# Apple Watch check-in

**Design and test plan · 13 December 2026.** A person can tell Cove how they feel without speaking. This is self-report. A separate simulator experiment tests whether a Watch pattern could be a useful time to ask. No symptom is inferred from a tap, silence, heart rate or movement.

The current [Pulse check](pulse-check.md) compares readings at rest and on steady walks only for manual review. It cannot open a question or start taps. The trials below describe the older offline rule.

## User path

Open Cove on the Watch and choose **Menu → Check in** when idle. The question asks “Feeling detached or unreal?” **Yes** and **Unsure** offer the same optional 30 seconds of wrist taps. **No / Skip** closes the question. Only **Start taps** runs the exercise from this offer. **Not now** closes it. For immediate access, **Wrist only** still skips the question. **End** stops the exercise.

The Watch keeps only the current screen in memory. It never saves or sends the answer, asks the phone to play, or issues a notification. Each screen expires after 60 seconds. Leaving the active screen clears the question or offer. A new session or pending End takes priority. The first 400 milliseconds of an offer ignore a second tap to avoid an accidental start. Review the wording with users and a clinician before any public release.

## Offline experiment, version 1

Freeze these settings before scoring. No participant input or reserved cases from earlier rounds. The experimental input consists of invented 30-second summaries, with an earlier fictional personal reference. The last two intervals cover one minute after a scripted change. None of the case labels or response choices go to the rule.

1. Check for a rise **or** fall of at least 15 beats per minute from the reference in the same direction across both intervals. A short spike or reversal fails.
2. Also require low wrist motion in both intervals, at most 0.12 m/s² of gravity-free acceleration averaged by root mean square.
3. Also require the two preceding intervals to have been quiet, with the same motion limit and pulse within 8 beats per minute of the reference. This tests recent activity as an alternative explanation.

These are invented engineering cutoffs. Each required interval needs quality of at least 0.8 and delivery between 0 and 30 seconds after its end. Missing, invalid, duplicate, out-of-order or stale required samples give no decision. Assume fresh wear status and a usable reference only when the fixture explicitly supplies them. Decisions happen on final receipt. Each independent trial can produce at most one question. No background service, live sensing, system alert, unsolicited tap or automatic start.

Compare the three rules on the same held-out invented cases. Use eight profiles (sustained rise, sustained fall, brief rise, reversal, no change, motion, recent walk and smaller rise), each with immediate, 10-second, 30-second, 75-second or missing final input. Each timed case has a control with exactly the same observations and an ordinary explanation. Each trial contributes a one-minute scored period. Report hits, misses including abstentions, ordinary prompts per scored control hour, evaluable fraction and median lag from scripted onset including receipt delay. An unanswered question never counts as self-reported symptoms. To merit further investigation require at least half the scripted changes flagged, no ordinary prompts and at least 80% coverage, including under imperfect delivery. No success here could establish clinical accuracy.

The [Apple Watch measurement guide](https://support.apple.com/en-lamr/120277) describes variable intervals between background pulse readings. A [daily-life study in people with PTSD](https://pubmed.ncbi.nlm.nih.gov/39798482/) found substantial variation in pulse during dissociation. The population differs from people with DPDR. Neither source validates the timing assumptions or detection rule here.

## Results on invented examples

**Keep automated questions out of the app on real watches.** Each rule asked the same question for a scripted change and its matched ordinary activity. For instance, an exciting finish and a scripted change both had pulse readings of 67, 69, 85 and 86 with little movement. Adding more conditions eliminated some prompts but always lost just as many scripted changes.

| Conditions | Changes flagged out of 40 | Misses | Ordinary prompts out of 40 | Prompts per scored control hour |
|---|---:|---:|---:|---:|
| Sustained pulse change | 12 | 28 | 12 | 18 |
| Plus low motion | 9 | 31 | 9 | 13.5 |
| Plus a quiet minute beforehand | 6 | 34 | 6 | 9 |

Every rule could evaluate 24 of 40 pairs (60%). The 16 trials per group with 75-second or missing delivery gave no decision and counted as misses for scripted changes. With usable input, each decision took 60, 70 or 90 seconds from the scripted change, with a median of 70 seconds for prompts. None gave advance warning. The hourly column divides by just 40 minutes of deliberately challenging control examples. These are repeated variations of eight invented profiles. They cannot estimate the rate of real episodes, false alerts in ordinary life or clinical accuracy.

## Repeat the experiment

From the repository root on a Mac with Xcode installed, run the offline comparison. It requires no device.

```sh
work=$(mktemp -d)
xcrun swiftc -D DEBUG -warnings-as-errors ios/Shared/WristSignalReplay.swift \
    ios/Tools/WatchCheckIn/main.swift -o "$work/compare"
"$work/compare" > "$work/synthetic.csv"
cat "$work/synthetic.csv"
```

For the screen demonstration, use a single Watch simulator with the **CoveWatch** scheme in Debug. Set the two launch arguments `-CoveCheckInReplay` and `rise`. The labelled **Demo · Fictional** question also appears with `fall` and `suspense`. The examples `walk`, `late` and `missing` leave the home screen alone. Each launch replays a complete invented example immediately, without measuring the wearer or waiting for real time. Remove the arguments to test manual use.

The replay is excluded from physical watch builds and Release. The Release simulator build ignored the same `rise` arguments and opened the ordinary home screen. The automatic experiment has no access to health readings or motion sensors. It cannot initiate an exercise.

## Local verification on 13 December 2026

- Connected Xcode opened the correct Cove project and scheme, then timed out on build. Local Xcode ran the **Cove** scheme on one iPhone simulator. All nine new checks and 12 existing Watch synchronization tests passed. Xcode flagged two potential interface delays in the existing audio session tests.
- Five interface tests passed on a 40 mm Apple Watch SE simulator with the phone offline. The temporary test project used identical Watch and shared source files. The tests covered agreeing, declining, skipping, relaunching, starting and ending local taps, direct wrist-only access and six fictional inputs. All test sets had zero skips. The offline comparison produced identical results on a repeat run.
- No physical Watch, pairing, perceptible taps, live sensor delivery, battery impact, or clinical performance was tested. No public build was distributed.
