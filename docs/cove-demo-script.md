# Cove in 55 seconds

**Film the mug, phone and Watch separately.** The default cut shows one manual exercise and a private Watch check-in. Record the narration below once, leaving a second for the sound of the mug touching the table. Keep that sound and the first chime clear of music.

## Boxed motion graphics for the current build

Use a thin rectangular frame for each phone or Watch shot, with a short label and aligned axes. For the lock sequence, pair **Play Cove** on iPhone with **Start Cove** in Android Quick Settings. Show **Stop Cove** as a separate control on both. Label this an illustration of setup. Chimes can use the speaker.

For the Watch insert, show **Auto-start taps → Enable once** before the [automatic demo](../ios/Evidence/Cove-Pulse-Auto.mp4). Keep **Simulated readings** visible. Plot two separate points at 94 and 97 bpm above the quiet reference of 74. Use a second strip for wrist motion. Keep the five-second countdown intact. Suggested line “For this check only, I can let Cove start wrist taps if my pulse changes while I’m still. I have five seconds to cancel.” The [ask-first clip](../ios/Evidence/Cove-Pulse-Ask.mp4) shows the default choice. Don’t splice the two choices into one event.

## Voiceover

> When the room feels far away, where do I start?
>
> One tap starts Cove, an offline grounding exercise on iPhone and Android.
>
> I follow one chime as it fades. Then I feel the ridges on this mug. And I listen for one sound in the room.
>
> I can repeat a step, skip ahead, or turn off the sound and keep reading.
>
> On Apple Watch, I can check in. Even “Unsure” is an answer. Cove doesn’t save it or send it.
>
> I can choose thirty seconds of wrist taps without my phone, and stop whenever I like.
>
> Cove. One small way to notice what’s here.

## Shot list

Use the narration as subtitles. Keep the short labels below clear of buttons. Mark simulator footage **Simulator demo** and leave the Watch silent.

| Time | Picture and action | Short label |
| --- | --- | --- |
| 0–5 s | Overhead shot of a ridged mug and a phone on a desk. A hand reaches for the phone. Start the first line immediately. | Cove |
| 5–11 s | Show [iPhone](screens/cove-iphone-home.png) and [Android](screens/cove-android-home.png) side by side. Cut in to the iPhone and tap **Start**. Let the first chime ring over the lake. | One tap · Works offline |
| 11–15 s | Tap the three lines at top right to open **Menu**. Hold on **Follow the chime.** | Spatial chimes |
| 15–20 s | Tap **Next**. Hold on **Notice your hands.** Cut to a fingertip following a ridge on the mug. | Notice a texture |
| 20–24 s | Advance to **Listen to the room.** Cut back to the desk. Set down the mug and let the audience hear it. | [Mug touches table] |
| 24–32 s | In a second take, show **Repeat** and **Next** during the first step. Tap **Use silence** while a note is playing. Show **Look around.** Tap the square beside **Done** to stop. | Read without sound |
| 32–41 s | With the phone session ended, show the idle Watch. Tap **Check in**. Hold on **Feeling detached or unreal?** Choose **Unsure**. | Your answer isn’t saved or sent |
| 41–49 s | Hold on **30 seconds of wrist taps?** Show both **Start taps** and **Not now**. Tap **Start taps**, show the wrist countdown, then **End**. | Wrist only · 30 seconds |
| 49–55 s | Return to the mug, then the two lake screens. Hold the last frame for two seconds. | Cove · iPhone and Android · Apple Watch companion · Prototype |

## Capture notes

1. Open [Cove.xcodeproj](../ios/Cove.xcodeproj) in Xcode. Run **Cove** on an iPhone simulator. Before recording, choose **Menu → Session length → 30 seconds**, **Sound mode → Spatial**, **Settings → Your second cue → Hands**, then **Done**. Leave **Voice guide** off. Record the three prompts in one take, using **Next** before each ten-second step expires. Record the silence shot separately so the first prompt is still visible when you switch modes.
2. Run **CoveWatch** on a Watch simulator without replay arguments. Choose **Menu → Check in** for the manual check-in. The phone can be offline. Keep the Watch app in front. The simulator shows the timer and controls. Physical taps need a real Watch.
3. If the screen recording lacks audio, align the beginning of the [bundled 30-second stereo score](../engine/audio/src/main/res/raw/cove_30_spatial_plain.m4a) with the first ripple. Fade it out before the mug lands. Use the [audio credits](../ios/Cove/Media/cove_audio_credits.txt) with the recording. Keep the tap-only shot free of added buzzes.

## Swaps for 32–49 seconds

**No Watch footage available.** Film the idle phone’s **Menu → Session length** choices, **Sound mode**, then **Settings → Your second cue → Color**. Tap **Done → Start → Menu → Next** to reveal **Find a color.** Cut to the mug’s color. Say “I can choose thirty seconds, ninety seconds, or three minutes. And if I’d rather look around, I can choose a color to find. Today, it’s the blue on my mug.” Match the last line to the actual color.

**Want to show the sensing experiment today?** Use the [Watch replay](watch-check-in.md#repeat-the-experiment) in a Debug simulator with `-CoveCheckInReplay rise`. Keep **Demo · Fictional** visible and add **Simulated readings** throughout. Say “We’re testing when to offer a check-in. Here, invented pulse and movement readings bring up a question. I still choose whether to start.” Show **Unsure → Start taps → End**. The replay cannot establish live monitoring or accuracy.

**Live feature, only after a successful hardware recording.** Show the user opting in, a real sensor-triggered prompt and the exact action that followed. If it asks first, say “I turned this on. When my readings changed, Cove offered a check-in. I chose to start.” Use **Opt-in check-in**. Only if the recording also shows automatic playback with no start tap, show the opt-in setting and **End** and instead say “I enabled automatic wrist taps. When my readings met the rule, the taps started. I can end them here.” Label any time cut. Describe only the device behavior demonstrated.

Keep claims of episode detection, zero false alarms, symptom relief, locked playback and guaranteed private audio out of this cut. The [earlier paired video](../ios/Evidence/Cove-Demo.mp4) shows simulator coordination with an older soundtrack. It cannot substitute for a recording of the current Watch question or a live trigger.
