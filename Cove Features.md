# Cove

**Cove is an offline grounding app for moments when you feel distant from yourself or your surroundings.** Choose an exercise ahead of time. When it’s hard to decide what to do, one tap starts it on iPhone or Android.

## What makes Cove different

- **One decision in the moment.** Your preferred exercise is ready on the first screen. You can also start from a Home Screen widget.
- **The sound leads back to the room.** With stereo headphones, harp and vibraphone chimes move from side to side, settle in the center, then fall quiet. The final sound comes from your surroundings.
- **A quiet option on your wrist.** The Apple Watch can guide you with taps, even when your iPhone is out of reach. You can also check in privately without saying anything aloud.

## How a session works

1. **Follow the chime.** Listen as a note fades, or choose taps or a silent visual prompt.
2. **Notice a detail.** Feel a texture under your fingers, notice the floor under your feet, or find a color nearby.
3. **Listen to the room.** Notice one sound around you or a moment of quiet. Cove ends the session on its own.

## Features on iPhone and Android

| Feature | What you can do |
| --- | --- |
| Quick start | Tap **Start** in Cove or add the **Start Cove** Home Screen widget. |
| Session length | Choose **30 seconds**, **90 seconds** (the default) or **3 minutes**. |
| Sound and touch | Choose **Spatial** for directional chimes, **Centered** for a fixed sound, **Taps** for vibration on supported devices or **Silent** for text. |
| Voice guide | Confirm your current headphones to hear optional spoken prompts. Changing outputs or restarting Cove clears confirmation. |
| Personal settings | Choose hands, feet or color, set the sound level and try the sound. Cove saves settings on the device. |
| Playback controls | Pause, resume, repeat a step, skip ahead, switch to silence or stop. Tap the square to end early. |
| Private check-in | While idle, choose **Menu → Check in**. **Yes** or **Unsure** offers 30 seconds of phone taps. **Start taps** runs once and keeps your usual exercise settings. **No / Skip** closes the question. Your answer is never saved or sent. |
| Feedback and support | Give optional feedback after a session or open offline support information. You decide whether to call or text. |
| Privacy | The exercise works without an account, internet connection or microphone. Cove doesn’t save your feedback. |

## Apple Watch

- Tap **Start** when the Watch says **With iPhone** to play together. The same button becomes a square Stop. Open **Menu** to pause, resume, repeat or skip.
- **Wrist only** appears under Start when the phone is out of reach or in **Menu** when connected. It runs a 30-second exercise with taps and on-screen prompts, without needing the phone.
- **Menu → Check in** asks “Feeling detached or unreal?” Choose **Yes** or **Unsure** to see an offer for wrist taps. **No / Skip** closes it. The answer stays off the phone and isn’t saved.
- **Menu → Pulse check → Begin check** compares your pulse with separate references for rest and steady walking. When safe, tap **Review & end** before 15 minutes to see the results. Cove asks for read-only access to heart rate, walking averages and motion for this option. It saves and sends no readings. No alerts or exercises follow a pulse change.
- **Menu → Tap timer** schedules one 30-second wrist exercise in **30 seconds** or **1 minute**, even without the phone. Keep Cove frontmost. **Start now** skips the wait, **Cancel** cancels it and **End** stops the exercise.

## Other ways to start

- **iPhone** supports Siri, Shortcuts, an optional daily reminder and the Action button on supported models. A reminder waits for a tap. You can set up a separate time or Focus automation in Shortcuts.
- **While locked**, add **Play Cove** on the iPhone Lock Screen (iOS 18+) or **Start Cove** in Android Quick Settings. Add **Stop Cove** separately on either phone to end playback. A fresh locked start plays chimes without voice. Android can vibrate along if enabled. Silent and Taps modes stay quiet. Chimes can come through a speaker. Opening the full app may require unlocking.

## What the sensors can show

The Watch compares heart rate with recent personal readings. It checks activity, cadence, wrist acceleration and rotation to separate a steady walk from sitting still. If readings are sparse or disagree, you may see **Not enough readings**. An unanswered check-in or a disconnected phone never starts taps. The Android debug build has a separate **Signal replay** with invented inputs and manual Start.

**For the video.** Keep **Simulated readings** visible on the Debug Watch simulator. Use two boxed plots. At rest, show a 74 bpm reference and two 94 bpm readings. Walking, show a 105 bpm reference and two 106 bpm readings. Show **Review & end** before revealing either result. Film **Tap timer** separately, starting with the explicit delay choice. The [earlier clips](docs/demos/README.md) showing a sensor-triggered question or countdown describe a retired prototype.

**Limits.** Ordinary activity and a fictional episode gave identical results when fed the same readings in a [scripted comparison](docs/pulse-check.md#reproducible-counterexamples). Cove cannot identify dissociation, guarantee zero false positives or establish symptom relief. Physical Watch delivery, locked playback and Bluetooth routing still need hardware checks.

[Current demos](docs/demos/README.md) · [Pulse check setup and limitations](docs/pulse-check.md) · [Locked controls](docs/locked-playback.md) · [55-second recording script](docs/cove-demo-script.md) · [iPhone screen](docs/screens/cove-iphone-home.png) · [Android screen](docs/screens/cove-android-home.png) · [30-second stereo chimes](engine/audio/src/main/res/raw/cove_30_spatial_plain.m4a)
