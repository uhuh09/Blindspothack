# Could heartbeat variability reduce false offers?

**The extra signal did not separate the two groups reliably.** This offline experiment extends Cove’s [Watch simulator rule](../../../docs/watch-check-in.md). Only invented numbers enter the comparison. It does not read a Watch, collect health data, show a person a prompt or initiate playback.

## Result with timely delivery

| Required observations | Scripted changes flagged | Changes missed | Everyday false offers |
| --- | ---: | ---: | ---: |
| Sustained pulse change, low motion and quiet lead-in | 5/8 | 3/8 | 5/8 |
| Also require a 30% drop in heartbeat variability | 3/8 | 5/8 | 3/8 |
| Also require a 50% drop in heartbeat variability | 2/8 | 6/8 | 2/8 |

The strictest rule still flagged ordinary waiting for results and giving a toast. With the extra reading available immediately, a flag arrived 62 seconds after the scripted change. A 30-second delivery delay moved that to 90 seconds. With a 75-second delay or a missing reading, both added rules abstained on every trial, missing all eight changes. These are deliberately challenging examples. They do not estimate anyone’s likelihood of an episode or real false alert rate.

**Separate sensitivity check after scoring.** Even choosing a cutoff after seeing the answers, the best possible result for this extra condition with zero everyday flags was one of eight changes. The only separation was 22 versus 23 milliseconds. Subtracting one millisecond from the ordinary observations eliminated that separation. This is an invented perturbation, not a measured Watch error. No cutoff was selected for use.

## Plan before running

Use eight new pairs. Each pair shares the same pulse, motion, timing and reference values for an invented symptom change and an everyday situation. Vary the extra reading across the pair in some cases. Include an exact match, a near match, a difference in the expected direction, a difference in the opposite direction, recent movement, a transient pulse spike and no pulse change. The rule never sees a label. The scripted change is at 60 seconds. Each independent trial ends after a single decision.

Compare Cove’s existing pulse, low motion and quiet lead-in rule against that rule with an extra requirement. Use SDNN, the standard deviation of the time between normal heartbeats in milliseconds. In one variant require a drop of at least 30% from an earlier reference. In the other require at least 50%. Use a fixed fictional 50 ms reference for both variants. These thresholds are engineering examples with no clinical interpretation.

Use four adjacent 30-second summaries ending at 120 seconds with two seconds of delivery delay. Require any extra SDNN observation to cover exactly the final minute and to arrive within 30 seconds of its end. Compare SDNN delayed by 0, 30 or 75 seconds and missing. Use the last required arrival for the decision time. Apply the same scenarios to the unmodified comparator, which requires no SDNN. Count every unavailable scripted case as missed. The same pairs across schedules are repeated tests, not independent people.

Keep the existing experiment gate for each schedule. Flag at least half the changes, produce zero ordinary prompts and have all required data on at least 80% of trials. Failing any one means no live automation. Even passing would require separate clinical and device validation.

## Run

From the repository root on a Mac with Xcode installed, run the following.

```sh
work=$(mktemp -d)
xcrun swiftc -D DEBUG -warnings-as-errors ios/Shared/WristSignalReplay.swift \
  ios/Tools/WatchVariability/*.swift -o "$work/compare"
"$work/compare"
```

Run `"$work/compare" --bounds` to include the separate sensitivity check. The comparison sits outside the app targets. It models an idealized measurement interval. Apple documents [discrete SDNN samples](https://developer.apple.com/documentation/healthkit/hkquantitytypeidentifier/heartratevariabilitysdnn) and [limits on background delivery](https://developer.apple.com/documentation/healthkit/hkhealthstore/enablebackgrounddelivery%28for%3Afrequency%3Awithcompletion%3A%29). Neither guarantees a sample aligned with a particular minute. A [depersonalization laboratory experiment](https://pubmed.ncbi.nlm.nih.gov/25859177/) examined high-frequency heart-rate variability during specific tasks. Its finding cannot establish a threshold for SDNN or identify everyday episodes.
