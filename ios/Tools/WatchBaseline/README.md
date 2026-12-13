# Watch demo with a personal reference

**Offline prototype only.** An invented Watch stream can open the existing fictional check-in. The rule can flag a change in pulse during stillness. It cannot tell why it changed. No HealthKit queries, motion access, background monitoring, stored answers, notifications or automatic playback.

## Try it

In Debug on a Watch simulator, use the CoveWatch scheme with the launch arguments `-CoveCheckInReplay personal-shift`. The demo fast-forwards the fictional data before opening the question. Try `personal-suspense` for a sports spectator with identical readings, `personal-usual` for a similar pulse change already in the reference, and `personal-late` for an expired reading. The last two should leave the home screen alone. The existing `rise`, `fall`, `late`, `walk`, `missing` and `suspense` demonstrations retain their behavior. Remove both arguments to return to manual mode.

**Yes** or **Unsure** leads to an offer. Only **Start taps** authorizes this exercise. **No / Skip**, **Not now** and expiration start nothing. **Wrist only** remains independent. The simulator rule is excluded from Release and physical Watch builds.

## Fixed comparison

All cutoffs are provisional engineering choices. Compare the [original quiet-minute rule](../../../docs/watch-check-in.md) with the same rule plus a veto for familiar changes. Each independent trial contains 24 nonoverlapping 30-second windows. Use 20 previous quiet windows as an invented reference, followed by one quiet minute and one scored minute. Compute the median pulse and the median absolute deviation (MAD) of the reference. No future or scored windows update it.

Keep the original two-window same-direction shift of at least 15 beats per minute (bpm) with quiet wrist motion. Also require both shifts to reach the larger of four scaled MADs (4 × 1.4826 × MAD) and the largest previous absolute departure plus 3 bpm. The margin suppresses a near repeat. The MAD check withholds decisions for noisy histories. A single extreme reference can also suppress a subsequent event. The original comparator gets the same median. Reference windows require motion ≤0.12 m/s². All windows require quality ≥0.8, timely ordered delivery within 30 seconds, plausible pulse, assumed wear and no charging. A gap invalidates this trial. The class handles at most one decision per trial. There is no continuous service or cooldown claim.

Each stream is paired with an ordinary explanation using identical history, sensor values and delivery. Ten invented pairs cover rise, fall, a familiar rise and fall, broad variation, transient change, reversal, no observable change, recent activity and small change. A scripted event begins at second 660. Assess once after second 720 with final delivery delays of 2, 30 or 31 seconds, or missing. The final receipt determines the time. Report misses including abstentions, false prompts, eligible pairs, median lag and false prompts per scored ordinary hour. A prompt in even one ordinary example rejects automated deployment. A missed event is still a miss when data are missing. No previous reserved test profiles are used.

## Reproduce from the repository root

```sh
work=$(mktemp -d)
xcrun swiftc -D DEBUG -warnings-as-errors ios/Shared/WristSignalReplay.swift \
  ios/Shared/WristBaselineReplay.swift ios/Shared/WristCheckIn.swift \
  ios/Tools/WatchBaseline/main.swift -o "$work/check"
"$work/check"
```

This is a software stress test. Repeated variations of ten scripts have no population interpretation. [Apple documents variable background pulse intervals](https://support.apple.com/en-sa/120277). A [depersonalization study](https://www.frontiersin.org/journals/neuroscience/articles/10.3389/fnins.2015.00089/full) examined responses to laboratory tasks. It did not establish an episode detector using these thresholds.

## Outcome

**Keep this in simulation.** At both usable delays the extra check suppressed three ordinary prompts and missed three additional scripted changes. A spectator reacting to an overtime goal and someone settling into a chair still passed. The same data with a different story always produced the same decision.

| Final delay | Rule | Usable pairs | Flagged changes | Misses | Ordinary prompts | Lag from onset |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| 2 s | Original | 10/10 | 5/10 | 5/10 | 5/10 | 62 s |
| 2 s | Personal | 10/10 | 2/10 | 8/10 | 2/10 | 62 s |
| 30 s | Original | 10/10 | 5/10 | 5/10 | 5/10 | 90 s |
| 30 s | Personal | 10/10 | 2/10 | 8/10 | 2/10 | 90 s |
| 31 s or missing, each | Both, separately | 0/10 | 0/10 | 10/10 | 0/10 | No decision |

There are just ten scored control minutes per schedule. The CSV’s hourly rates extrapolate from those minutes. Zero prompts with unusable data means no coverage. The comparisons measure prompts, never a confirmed attack, a prediction or a treatment outcome.

The Mac checks also exercise invalid inputs, a reference change with otherwise identical final samples, repeated delivery, the existing examples, and the real check-in state machine. They inspect the Start effect without playing any taps. Screen behavior, physical haptics and real-world accuracy have not been evaluated for these new examples.
