# Reading the Cove experiments

These recordings and results describe an earlier build. The [current acoustic exercise](../../docs/acoustic-audio.md) keeps the 20-second tap marker in the short exercise and leaves that moment free of music. The 30-second unguided version now has seven audible notes.

The question is whether the software can start a 30-second audio exercise from the wrist, continue with another app in front and dispatch matching wrist commands. This is a technical test with zero participants. No session was used to diagnose anyone, induce symptoms or estimate treatment effects.

## Paired app runs

The two processes ran on one Mac, iPhone 18 Pro and Apple Watch SE 3 (44 mm) simulators, iOS and watchOS 27.2. In the initial installation the Watch showed offline until relaunched. The runs below begin after the link was established. The start flag calls the same Watch action as the Start both button after a delay. The phone used the spatial setting without speech. Each direction uses a quiet delayed copy in the far ear. The chime onsets are at 0.18, 2.94, 5.70, 8.46, 10.18, 14.78, 20 and 27.35 seconds.

| CSV prefix | Scenario | Audio scheduling lead | Matched wrist requests |
| --- | --- | ---: | ---: |
| first- | Watch starts, phone goes to background during playback | 0.6 s | 7/8 |
| no prefix | Watch starts, phone goes to background during playback | 1.6 s | 8/8 |
| wake-first- | Phone already in background | 1.6 s | 7/8 |
| wake- | Phone already in background | 2.6 s | 8/8 |

The first run did not yet record scene transitions. The second run records the switch to Settings 5.99 seconds into playback. In the background-start test, the App scene is in the background before the Watch command. The phone never needs to bring its own screen to the front. One exploratory background start restarted the simulator process and dropped phone logging flags. We repeated it with the temporary debug marker so both logs were available. Timing varies between launches. These are engineering iterations, not a success rate. A single additional observation can change the conclusion.

During video capture a request took 6.55 seconds to reach the phone. The four-second freshness check rejected it. The expired- CSVs show this attempt. On the next attempt all eight cues matched while both apps stayed frontmost. The demo- CSVs record that run. The video uses the two simulator recordings with the Watch recording’s timestamp discontinuity corrected. The stereo audio is the exported PCM track aligned to the logged start and scaled to the app setting. The bars visualize the Watch log. No hardware haptic was measured. The Watch simulator can display a red system phone icon even while the Watch Connectivity session is exchanging messages. The logs establish what the apps exchanged.

Phone and watch rows with the bare event names contain a target time from the score and the sampled player time (phone) or local score position (Watch). Epoch seconds are sampled just after the software call. On playing rows, target_s is the scheduled start epoch. Scene rows record timeline position and player time. A received-start row records 1 for a foreground phone and 0 otherwise. On runtime-end, target_s and observed_s encode the watchOS reason and error codes. Local completion and later confirmation from the phone can each log a finish row. Match only bare cue rows. No health data is logged.

Estimate each audio onset by subtracting the player's offset past the target from the phone timestamp. Compare with the time just after calling the Watch haptic API. This assumes normal playback rate over a fraction of a second. This excludes Bluetooth latency, sound propagation and physical haptic latency. No microphone or accelerometer was used.

Run from the project root with Python 3.

```sh
python3 Tools/check_pair.py Evidence first-
python3 Tools/check_pair.py
python3 Tools/check_pair.py Evidence wake-first-
python3 Tools/check_pair.py Evidence wake-
python3 Tools/check_pair.py Evidence demo-
```

To repeat with the current code use two booted, paired simulators, the debug iOS app product path and a fresh output folder. The script installs the two apps, launches them, switches the simulated phone to Settings, captures both screens, and copies new trace rows. It uses a temporary marker in the simulator's app container. The trace code is excluded from physical devices and release builds. The rehearsal voice stays off.

```sh
bash Tools/paired.sh "$PHONE" "$WATCH" "$APP" /tmp/cove-switch
python3 Tools/check_pair.py /tmp/cove-switch
bash Tools/paired.sh "$PHONE" "$WATCH" "$APP" /tmp/cove-wake background
python3 Tools/check_pair.py /tmp/cove-wake
```

## Timing model

```sh
swiftc -O Shared/CuePlan.swift Tools/main.swift -o /tmp/cove-timing
/tmp/cove-timing > /tmp/cove-model.csv
diff Evidence/model.csv /tmp/cove-model.csv
```

Seed 0xc0fe. For each delay range sample 1,200 sessions, evenly split across 30, 90 and 180 seconds without narration. Each range has 26,000 planned cues. Each session is replayed under four policies, so there are 3,600 simulated scenarios. Each range uses uniform one-way message delays, in milliseconds 20–350, 350–1,800 or 1,800–3,500. These are stress assumptions, not observations of Apple networks.

A baseline sends one message per chime and plays it upon receipt even if late. All three shared schedules use the same one-way delay draw for the initial schedule, a uniform constant clock error of ±30 ms and a new uniform 40–52 ms poll interval each tick. They differ in scheduling lead. The app uses 0.6 s without a reachable Watch, 1.6 s with a reachable Watch and 2.6 s for a paired background start. The 0.6 s row also represents the first prototype paired timing. The cursor drops requests over 150 ms late. The 100 ms comparison is an engineering target. P95 is nearest rank among emitted taps only. Check missed cues and full sessions separately.

The model starts when the phone sends a schedule. It excludes time to open the Watch app, request travel to the phone, audio setup, interruptions, permanent disconnection, OS suspension, physical output delays and human response. If no one starts a session and there is no configured trigger, no audio starts. The model cannot show how often people will use a trigger or whether they will feel better.
