# Round 01 · Reaching Play and Stop with one hand

13 December 2026 · Local checks on `ios/cove`. The people and calls below are fictional. Use this note and [the round record](../improvement.md) to interpret the original [case handoff](../access/round-01.md).

## A4 · One hand on a bus

Jamie can recognise a familiar shape but may lose speech and cannot navigate menus. During setup, choose one audible mode, turn voice off and place the control where Jamie can reach it. Count wake, unlock and every swipe separately. Compare an ordinary commute with a moment of distress. The same taps can happen in either situation.

* On iPhone, [Play Cove](../../../ios/Widgets/CoveWidgets.swift) can start audio or resume a regular pause. Pressing it again during playback preserves position. The [system Stop command](../../../ios/Cove/MediaControls.swift) and [End Cove shortcut](../../../ios/Cove/CoveApp.swift) exist. The code alone cannot show that Jamie sees a fixed Stop button on the locked phone.
* On Android, wake, swipe down to the [Quick Settings tile](../../../app/src/main/kotlin/com/example/grounding/app/service/GroundingTileService.kt), select Start Cove and use Stop on the media card. Closing the shade may take another swipe. This route fails for someone unable to swipe. The Home Screen widget is separate.
* Neither locked audio shortcut starts Silent or Taps while locked. With Cove open, start once and stop once while playing. A pause can require Menu then Stop session. A press through fabric, focus, visibility without unlocking and actual cutoff within one second remain unverified.

Keep Play predictable. A second Play while already playing must never force a stop or rewind. A missed input cannot authorize a later start. Test deliberate Stop separately, including a paused exercise, a completed exercise and a replacement.

## P4 · A shared room and one earbud

Maya pauses at 7.05 seconds and removes an earbud. A widget tap must leave the exercise paused when output changed or cannot be confirmed. On unchanged headphones, two taps should resume exactly once at 7.05 seconds. After a deliberate Stop, a new Start can still play speaker chimes. See [setup and privacy limits](../../locked-playback.md).

Coder 2 reproduced the Android failure. Senior Coder 3 then found a change between approval and playback that the first fix missed. The revised coordinator and player recheck the connection. The earlier independent run passed 20 checks. The [integrated tests](../../../feature/home/src/test/kotlin/com/example/grounding/feature/home/WidgetResumeTest.kt) include recreation, replacement, unavailable output and Stop during the check.

The fresh five-module Android retest passed 146 tests across nine suites, with no skips. This includes 22 in WidgetResumeTest and 25 in PlaybackControlsTest. These are local software checks. A late system route notification and actual speaker leakage still require hardware verification. No iPhone build or device test ran for this retest.

## U4 · Staying in a conversation

Alex can still sign during an appointment but cannot navigate menus. The phone is propped up. An ordinary engaged call produces the same readings. The original rise from 78 to 84 is six beats per minute, below the illustrative threshold of eight.

[The follow-up](../../../tools/scenarios/test_call_receipt.py) checks whether a 30-second delivery deadline changes the result. Four new profiles cross four delivery schedules. Each of the 16 scripted one-minute calls has an ordinary twin. A missing wrist reading leaves a pair unevaluable. A lag of 30 seconds passes the deadline, 31 fails. Delayed batches never produce a backdated decision.

| Rule | Flagged changes | Misses | Ordinary calls flagged | Evaluable pairs | Median lag |
| --- | ---: | ---: | ---: | ---: | ---: |
| Pulse | 9/16 | 7 | 9/16 | 12/16 | 30 s |
| Pulse and still upright phone | 6/16 | 10 | 6/16 | 12/16 | 30 s |
| Both with timely delivery | 4/16 | 12 | 4/16 | 8/16 | 15 s |

Lag starts at the end of the second 30-second window, and ends when the last required reading arrives. Misses include unavailable pairs. These deliberately matched calls cannot estimate daily error rates. Every rule failed the requirement of at least eight scripted changes, no false offers and median lag at most 30 seconds. A delivery deadline says how old a reading is. It adds no information about how Alex feels. Keep the experiment offline, with no alerts or automatic playback.

## Repeat the checks

Run in the repository root with the local CoveBuild JDK and Android SDK. The first command runs seven original checks and three new ones. The second reproduces the original 60-second example on its own profiles.

```sh
python3 -B -m unittest discover -s tools/scenarios -p 'test_call*.py' -v
python3 -B tools/scenarios/compare_call_checks.py
PYTHONPATH=tools/scenarios python3 -B -c 'from test_call_receipt import results; print([results(n) for n in (1, 2, 3)])'
./gradlew --offline --max-workers=2 :feature:home:testDebugUnitTest :app:testDebugUnitTest :engine:intervention:test :engine:audio:testDebugUnitTest :engine:safety:test --rerun-tasks
```
