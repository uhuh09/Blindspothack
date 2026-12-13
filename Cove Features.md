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
| Feedback and support | Give optional feedback after a session or open offline support information. You decide whether to call or text. |
| Privacy | The exercise works without an account, internet connection or microphone. Cove doesn’t save your feedback. |

## Apple Watch

- **Start both** links wrist cues to the iPhone session. Pause, resume, repeat, skip or end from the Watch.
- **Wrist only** runs a 30-second exercise with taps and on-screen prompts, without needing the phone.
- **Check in** asks “Feeling detached or unreal?” Choose **Yes** or **Unsure** to see an offer for wrist taps. **No / Skip** closes it. The answer stays off the phone and isn’t saved.

## Other ways to start

- **iPhone** supports Siri, Shortcuts, an optional daily reminder and the Action button on supported models. A reminder waits for a tap. You can set up a separate time or Focus automation in Shortcuts.
- **While locked**, add **Play Cove** on the iPhone Lock Screen (iOS 18+) or **Start Cove** in Android Quick Settings. A fresh locked start plays chimes only. Voice stays off, Silent and Taps stay quiet, and chimes can come through a speaker. Opening the full app may require unlocking.

## Detection and automatic Start

The current Watch experiment uses invented pulse and movement readings to trigger a check-in. The Android debug build also has a simulated **Signal replay**. Label these scenes **Simulated readings**. Live Watch sensing and automatic wrist taps are in development.

**What the prototype can establish.** A pulse change can have many explanations. The earlier Watch test flagged 6 of 40 scripted changes and also flagged 6 ordinary examples. Cove cannot identify a dissociative episode, guarantee zero false alarms or establish that a session relieved symptoms. Locked playback, Bluetooth routing and physical Watch taps still need real-device checks.

[55-second recording script](docs/cove-demo-script.md) · [iPhone screen](docs/screens/cove-iphone-home.png) · [Android screen](docs/screens/cove-android-home.png) · [30-second stereo chimes](engine/audio/src/main/res/raw/cove_30_spatial_plain.m4a)
