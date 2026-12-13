# Cove | One tap and an optional signal replay

**Set up the exercise once. When choosing what to do is hard, tap Start.** The phone opens the saved exercise without presenting a list of techniques. The person decides whether to start and can stop immediately.

## Show the real shortcut first

1. Open Cove and choose the sound mode, level, length and second cue in **Menu**. For a quiet rehearsal, choose **Silent**. Chimes can play through speakers. Voice guidance requires separate confirmation on the current headphones.
2. Press and hold an empty spot on the Home Screen. In the widget gallery, find **Cove** and add **Start Cove**. Use the small widget on iPhone or the 2 × 2 widget on Android. On iOS 18 or later you can also add **Start Cove** to the Lock Screen or Control Center. Android also has a Quick Settings tile.
3. Return to the Home Screen and tap **Start** on the widget. Unlock if prompted. The usual Start button changes to a square. Tap the square to stop. Tapping the widget again during playback keeps the current session. When paused, iPhone waits for Resume and Android uses the tile’s Resume behavior.

## Try the separate experiment

Use the Android debug build on a launcher that supports app shortcuts. The normal Cove screen stays unchanged. Finish any active session first.

1. Press and hold the **Cove app icon** and choose **Signal replay**. This shortcut is separate from the Start widget.
2. Choose **Sustained change**. The demo fast-forwards through invented phone and watch readings. After two simulated minutes of change it asks **Start your saved grounding exercise?** Choose **Not now** to dismiss it.
3. Try **After a walk**. The readings were already elevated before the change, so Cove withholds the invitation. **Usual activity** produces no invitation either. **Missing watch data** shows what happens when the detector lacks reliable information.
4. Choose **Same readings, different cause**. This everyday example has exactly the same data as the first example. The detector makes the same offer. The demo identifies the false invitation using the known script label, which the detector never sees.
5. A deliberate tap on **Start** opens a real session using the same settings and checks as the Android widget. **Not now**, **Cancel replay**, or leaving the replay clears the pending choice. The demo never starts audio on its own.

**For the judges**

Cove removes the need to choose an exercise in the moment. The optional replay tests whether a change in simulated signals could prompt an offer. The paired examples show why the person stays in control.

## What the replay measured

The proposed goal of flagging at least half the scripted changes with zero false invitations was **missed**. These are tests of a rule on synthetic inputs. There were no participants, episode labels from people, real sensors or background monitoring.

| Measure | Result |
|---|---|
| Scripted changes flagged in time | 82 of 168 (48.8%). The other 86 count as misses. |
| Time from scripted onset to invitation | 34 at two minutes and 48 at three minutes. Median three minutes. |
| False invitations | 24 in 240 control replays covering 120 scored hours, or 0.20 per simulated control hour. |
| Identical readings with another cause | 24 false invitations in 24 matched replays. The other 216 controls produced zero. |
| Unusable data | 404 of 24,480 scored samples. All 24 target replays with a missing reading were missed. |

The rule checks the two minutes before a sustained change. That check reduced control offers from 72 to 24 by withholding all 48 that followed exercise or an earlier pulse rise. It also reduced target offers from 125 to 82, losing 24 after movement and 19 after data loss. With identical inputs, tightening the cutoff alone cannot separate a matched pair. A different mix of scenarios would give different rates.

See [results by scenario](signal-replay.csv). Each of 17 scenarios uses 24 synthetic profiles. The same seeds pair profiles across scenarios. These are dependent stress tests, so the rates have no population interpretation. The five on-screen examples are separate from the scored suite.

## How to reproduce the test

From the BlindspotHack root with JDK 17 and the Android SDK configured, run the following. The replay tests need no device.

```sh
./gradlew --max-workers=2 :engine:calibration:test :engine:calibration:spotlessCheck :app:assembleDebug
```

The app is built at `app/build/outputs/apk/debug/app-debug.apk`. For device checks, run only one emulator or simulator at a time, including previews and test clones. The replay is confined to Android debug builds. No new permission is required. The app keeps synthetic readings in memory only. It does not save offers or send notifications from the demo.

- **Inputs.** `ReplayEvaluationTest` uses seeds 20261213 through 20261236. Each run begins with 20 clean 30-second samples to establish a baseline. The next 60 samples count toward the results, including gaps and cooldown. Across 408 runs that gives 84 target hours and 120 control hours after warm-up.
- **Decision.** `SyntheticChangeDetector` compares motion, active screen time and simulated pulse with a rolling median and median absolute deviation, a measure of typical variation. All three inputs need quality of at least 0.8. The rule requires low motion, at least 25 active screen seconds per sample and a relative pulse rise together for four consecutive samples. Missing or unreliable data breaks the sequence. These thresholds are engineering choices for simulation.
- **Context.** `ReplayFilter` also checks four usable samples before that sequence. It withholds offers if movement exceeded the baseline by more than 0.40 m/s² or pulse exceeded it by more than 8 beats per minute. A raw candidate starts a 30-minute cooldown even when withheld. Cooldown accounted for 6,358 scored samples.
- **Scoring.** The first invitation after onset and no later than the scripted end earns a hit. Late, duplicate or off-target invitations count as false. Brief changes and missing data stay in the denominator. The detector settings were fixed before scoring. No thresholds were fitted to these outcomes.
- **Output.** Find the CSV in the `system-out` section of `engine/calibration/build/test-results/test/TEST-com.example.grounding.engine.calibration.ReplayEvaluationTest.xml`. In the CSV, `raw` counts candidates before the context check, `withheld` counts those it blocked, and `delaysSec` gives seconds followed by the number of hits at that delay. The test verifies identical measurements for matched pairs.

## Limits on the claim

An offer comes **after** a scripted change. Cove cannot identify the cause, forecast an episode of depersonalization/derealization disorder (DPDR) or establish that the exercise helps someone clinically.

A [laboratory study of depersonalization disorder](https://www.frontiersin.org/journals/neuroscience/articles/10.3389/fnins.2015.00089/full) found different cardiovascular responses across tasks. In a [daily-life study of people with PTSD](https://pubmed.ncbi.nlm.nih.gov/39798482/), heart rate varied even within individuals and showed no average difference from baseline during reported dissociation. That study examined a different population. Neither study validates automatic DPDR detection using these signals.

Any claim about real-world performance would require separate, consented evaluation with people, independently defined episodes, everyday comparison periods, and a way to report missed events, false invitations and burden. Until then the working feature is one-tap access to a saved exercise.
