# Pulse check on Apple Watch

**Cove compares pulse readings at rest and on steady walks. It cannot tell whether you are dissociating.** An ordinary activity can produce a repeated change. A person can feel detached while their pulse stays near its usual level. Neither result tells you whether you need help or whether an exercise worked.

## How to use it

1. When safe, open **Menu → Pulse check → Begin check** on the Watch. On a physical Watch, allow read access to Heart Rate and Walking Heart Rate Average in Health, plus Motion & Fitness. Manual Start and Tap timer need none of those data.
2. Keep Cove frontmost. Walk normally or sit quietly. You can switch between the two. Stop somewhere safe before using the screen. You can choose **Start taps** immediately or **Cancel** to erase the check.
3. Choose **Review & end** before the 15-minute limit. This ends collection and shows a separate summary for each activity. At least one pair of higher or lower readings will be reported even if a later pair was near the reference. **No repeated shift** means there was a usable pair without a repeated change. **Not enough readings** means the comparison was unavailable. Neither message rules out symptoms.
4. **Done** dismisses the summary. It also clears after one minute or when the app loses focus. At the 15-minute limit an unfinished check clears without a notification. Leaving Cove, losing extended runtime or starting another session can end the check earlier.

### When reaching the phone is difficult

- **Start** still works on either phone. Use **Wrist only** for 30 seconds of taps without a phone. **Menu → Check in** is a private question you can open yourself.
- To plan ahead, sit somewhere safe and choose **Menu → Tap timer → Start in 30s** or **Start in 1 min**. Keep Cove frontmost. The timer starts one 30-second wrist exercise, even if the phone is unreachable. No phone audio is requested. **Cancel** abandons the timer, **Start now** skips the wait and the square **End** stops the exercise. A new timer always needs a new choice.
- Backgrounding Cove, a competing playback session, runtime interruption or waking more than a second late cancels the scheduled start. Verify timing, wrist-down behavior and haptic delivery on physical hardware before relying on it.

The timer is independent of the comparison. Pulse shifts, silence, missed replies and phone disconnection cannot arm it. The old sensor-triggered question and automatic countdown have been removed. [Earlier simulator videos](demos/README.md) document the previous build.

## What the evidence supports

A [daily-life study of people with PTSD](https://pubmed.ncbi.nlm.nih.gov/39798482/) recorded 164 self-reported dissociative events. Heart rates varied both within and between people. Mean heart rate during events did not differ from baseline and the change did not reliably track intensity. A [review of 28 PTSD studies with 1,300 participants](https://pubmed.ncbi.nlm.nih.gov/36340007/) found no consistent pattern across physiological markers. Those populations do not represent every dissociative disorder. A [review specifically about depersonalisation-derealisation disorder](https://pubmed.ncbi.nlm.nih.gov/38944228/) also reported inconsistent autonomic findings across tasks and limitations in the underlying studies.

These findings do not establish a threshold for identifying an episode at home or on a walk. Cove uses motion to decide when comparing pulse is reasonable. It makes no symptom prediction. Removing sensor-triggered alerts prevents unwanted prompts. It tells us nothing about diagnostic specificity.

[Apple describes variable intervals between background pulse samples](https://support.apple.com/en-lamr/120277). A 15-minute session may produce too few usable readings. [Motion metadata may be absent](https://developer.apple.com/documentation/healthkit/hkmetadatakeyheartratemotioncontext). [Extended runtime](https://developer.apple.com/documentation/WatchKit/using-extended-runtime-sessions) lets the app remain frontmost for a bounded session. Cove starts no workout and provides no all-day monitoring.

[Watch heart rate variability](https://developer.apple.com/documentation/healthkit/hkquantitytypeidentifier/heartratevariabilitysdnn) and [motion from supported headphones](https://developer.apple.com/documentation/coremotion/cmheadphonemotionmanager) provide additional signals. The studies above do not validate these inputs, phone movement or a missed response as a way to separate dissociation from ordinary behavior in these settings. This version avoids those extra permissions and dependencies. The Watch can run the comparison without a live phone connection if the necessary history is available locally.

## What the code compares

The [sensor adapter](../ios/Wrist/PulseSensors.swift) reads HealthKit and Core Motion only for an opt-in check. It writes no Health data, saves no readings or query anchors and sends no measurements or results to the phone. There is no microphone, camera, location or network input. [Core Motion activity flags can overlap](https://developer.apple.com/documentation/coremotion/cmmotionactivity). Only a high-confidence, unambiguous stationary or walking classification qualifies. Running, cycling, transport, unknown and conflicting flags interrupt a comparison.

All [comparison thresholds](../ios/Shared/PulseCheck.swift) are engineering choices without clinical validation.

| Condition | At rest | Walking |
| --- | --- | --- |
| Personal reference | 12–60 sedentary Apple Watch readings spaced at least 30 seconds apart, from the latest 300 heart-rate samples in 48 hours | 7–28 distinct previous days of Apple walking heart-rate averages, selected from up to 60 records over 29 days. Today is excluded |
| Required pulse metadata | Sedentary | Active, corroborated by walking and steps |
| Stable motion before first reading and through the pair | 15 seconds. Wait at least 90 seconds after recent walking or steps | 30 seconds. Cadence 0.9–2.15 steps/s, within 0.18 steps/s of the initial rate, updated within 12 seconds |
| Maximum gravity-free acceleration and rotation | 0.35 m/s² and 0.4 rad/s | 9 m/s² and 5 rad/s |
| Minimum distance from the personal median | 15 beats/min | 25 beats/min |

A daily walking average blends different routes, inclines and effort. It is a rough reference for a current reading. Missing history in one context never causes a switch to the other reference. Cove requests wrist motion at 10 Hz and resets a pending pair across gaps over one second. Step rate uses the reported cadence or differences between fresh step totals.

Both readings must be on the same side of the median and reach the larger of the table minimum and four times the scaled median absolute deviation (scale factor 1.4826). Accepted readings are 30–210 beats/min, 20–360 seconds apart, at most 15 seconds old and from the Watch. User-entered readings are excluded. Stale or contradictory inputs break a pending pair. These numerical limits filter data and have no medical interpretation.

## Reproducible counterexamples

From the repository root on a Mac, run the same Swift comparison used by the Watch.

```sh
work=$(mktemp -d)
swiftc ios/Shared/PulseCheck.swift ios/Tools/WatchContext/main.swift -o "$work/context"
"$work/context"
```

The [replay](../ios/Tools/WatchContext/main.swift) deliberately assigns each of 12 invented streams two opposite interpretations. Neither label enters the code. The table gives counts for **each** label separately.

| Context | Streams per label | Repeated shift | Compared without repeated shift | Insufficient |
| --- | ---: | ---: | ---: | ---: |
| Sitting | 6 | 2 | 1 | 3 |
| Walking | 6 | 2 | 2 | 2 |
| Total | 12 | 4 | 3 | 5 |

A level walk at 106 and 107 bpm stayed near the walking reference of 105, even though both exceed the seated reference of 74. An uphill walk at 133 and 136 exceeded the walking threshold. The fictional episode with those same inputs produced exactly the same result. If each repeated change had triggered an alert, four ordinary scenarios would have triggered one. The counts illustrate ambiguity by construction. They cannot estimate how often these cases occur, clinical accuracy or false alarms per day.

In Xcode, run **Cove** tests on an iPhone simulator and **CoveWatch** UI tests on a Watch simulator. The Debug Watch simulator labels accelerated inputs **Simulated readings**. Review after six seconds to see two higher readings at rest and no repeated shift walking. Physical builds use the sensor adapter. See the [rule tests](../ios/CoveTests/PulseCheckTests.swift) and [Watch UI tests](../ios/CoveWatchUITests/PulseFlowTests.swift).

## What remains to verify

1. On a signed device build with HealthKit, verify refused and partial permissions, revocation, Watch source metadata, cadence availability, pulse delivery delays, device motion, battery use and interruption behavior. Check offline use, wrist down, expiry, Cancel and immediate End. No physical Watch was used in these tests.
2. Before studying symptom prediction, obtain appropriate ethics review and informed consent. Predefine the episode definition with clinicians and participants. Use independently recorded symptom reports, matched ordinary periods, uncertain labels and a time window fixed in advance. Include ordinary stress, hills, transport, post-exercise recovery and quiet rest. Do not infer symptoms from a missed response.
3. Evaluate silently on later days and people held out from development. Report false alerts per wear-hour, precision, missed events, latency and the fraction of time with insufficient data, with uncertainty intervals and separate results by person and activity. A finite test with no false alerts cannot guarantee zero future false alarms. Keep sensor-initiated playback disabled.
