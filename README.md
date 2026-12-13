# Cove

[Watch the current demos](docs/demos/README.md) · [iPhone Lock Screen guide](docs/demos/iPhone-Lock-Guide.mp4) · [Apple Watch Start and Stop](docs/demos/Watch-Start-Stop.mp4)

Cove is a short, offline grounding exercise for moments when it feels hard to decide what to do next. Tap **Start** to begin with your saved choices. The first session defaults to 90 seconds. Follow a chime, notice a physical detail or color, then listen to the room. A session ends on its own. You can pause, repeat a step, skip ahead, switch to silence or stop at any time.

[Cove features for the video](Cove%20Features.md) · [55-second demo script and shot list](docs/cove-demo-script.md)

[Headphone setup and audio checks](docs/acoustic-audio.md) · [Earlier Apple Watch demo](ios/Evidence/Cove-Demo.mp4) · [Evidence brief](ios/Evidence/Cove-Evidence.docx) · [Timing study](ios/Evidence/README.md) · [Device checks](docs/mobile-checks.md)

[iPhone home screen](docs/screens/cove-iphone-home.png) · [Android home screen](docs/screens/cove-android-home.png)

## Try it

For a guided first listen, put on stereo headphones at low volume. Choose **Menu → Sound mode → Spatial**, then **Menu → Voice guide → These are my headphones**. Tap **Start**. A recorded harp and vibraphone play from different directions, settle in the center, then fall quiet. Choose **Centered** if changing direction feels uncomfortable. The [audio guide](docs/acoustic-audio.md) covers the recordings, timing and headphone checks.

Tap the three lines at the top right to open **Menu**. You can set up the next session here. Choose a duration of 30, 90 or 180 seconds. Select Spatial for directional chimes, Centered for chimes straight ahead, Taps for vibration on supported hardware or Silent for text. Choose hands, feet or color as the second prompt. Cove saves your choices on this device. Voice confirmation stays with the current headphones and clears when the app restarts or the audio output changes. Start at a low volume. Chimes may play over the built-in speaker.

During playback the center button becomes a square Stop symbol. Tap it to stop immediately. Open **Menu** to read the current cue, pause, repeat, skip or switch to silence. **How it works** and **Support** are also in the menu. The home screen returns to **Start** at the end. Optional feedback stays in the menu and is never saved.

| Platform | Quick start | Run the project |
|---|---|---|
| iPhone and iPad | **Start**, the **Start Cove** Home Screen widget, Siri or Shortcuts. On iPhone you can also use a paired Apple Watch or add a Lock Screen or Control Center button on iOS 18+. | Open [Cove.xcodeproj](ios/Cove.xcodeproj) in Xcode and run **Cove** on iOS or iPadOS 17+. See [Apple setup](ios/README.md) for the companion. |
| Android | **Start**, the **Start Cove** Home Screen widget or the **Start Cove** Quick Settings tile. Quick start also offers optional playback notification controls. | Open the repository root in Android Studio with JDK 17 and Android SDK 35. Run **app** on API 29+. |

To put **Start** on your Home Screen, press and hold an empty area, open the widget gallery, find **Cove** and add **Start Cove**. Tap the widget to start your saved session. Unlock the phone if asked.

On either phone, choose **Menu → Check in** to answer privately and optionally start 30 seconds of taps. On Apple Watch, [Pulse check](docs/pulse-check.md) compares readings at rest and during steady walks when you request a review. It never starts playback or alerts you. A separate **Tap timer** schedules wrist taps in 30 or 60 seconds. Watch sensor delivery and haptics still need physical testing.

For [playback while locked](docs/locked-playback.md), add **Play Cove** to the iPhone Lock Screen on iOS 18 or later, or put **Start Cove** in Android Quick Settings. You can add **Stop Cove** separately on both. A fresh locked start plays saved chimes without spoken prompts. Anyone holding the phone can use the control and sound can come through the speaker. Silent and Taps stay quiet.

For the optional Android debug demo, press and hold the **Cove app icon** and choose **Signal replay**. This uses simulated readings. An invitation waits for your tap. See the [walkthrough and test results](docs/signal-replay.md).

Audio can continue with the screen locked. Text and taps pause when the app leaves the foreground. Support opens an offline list of resources. Calls and texts require a separate user action and phone service. No login, microphone, live sensor monitoring or always-on setup is needed. Cove does not diagnose, detect or treat episodes. The tests check app behavior and timing. There is no clinical efficacy result.

## How the platforms stay aligned

- The [Swift score](ios/Shared/CuePlan.swift) defines the chimes used on Apple devices. [Render the Android audio](tools/render-android-cues.sh) on a Mac with Xcode and FFmpeg after changing the score. Keep [Android cue timing](core/model/src/main/kotlin/com/example/grounding/core/model/CovePlan.kt) in sync and run the [checks](docs/mobile-checks.md).
- SwiftUI and Compose keep one primary button in portrait and landscape. Android uses reported fold positions to keep both controls together on an uninterrupted part of the screen.
- This branch adapts the Android audio route classifier, safety checks and support resources from [3aca403](https://github.com/uhuh09/Blindspothack/commit/3aca403dfa546b3081d6d38246ec41c7e09f632b). It uses the shared three-step exercise in place of the provisional five-minute Android session. The Android monitoring and Wear OS modules remain inactive. The Apple Watch companion runs from the iPhone project.

## Project notes

The original Android architecture, roadmap and reference documents describe the wider project and future plans. For the current prototype, use the run instructions above and the [device checks](docs/mobile-checks.md).

| If you want to… | Read |
|---|---|
| Understand what we're building and why | [docs/reference/](docs/reference/README.md) (source specs) |
| See how the code is organized | [docs/architecture.md](docs/architecture.md), [docs/modules.md](docs/modules.md) |
| Write code that passes review | [docs/conventions.md](docs/conventions.md), [docs/safety-and-privacy.md](docs/safety-and-privacy.md) |
| Write or run tests | [docs/testing.md](docs/testing.md) |
| Know what's in scope now | [docs/roadmap.md](docs/roadmap.md) |
| Understand why a decision was made | [docs/decisions/](docs/decisions/) |
| Open a PR | [CONTRIBUTING.md](CONTRIBUTING.md) |

## Repository layout

```text
ios/            SwiftUI app, Apple Watch companion, shared score and evidence
tools/          Audio export for the Android app
app/            Composition root: Application, MainActivity, services, Hilt wiring
core/           Shared foundations: model, common, database, preferences, designsystem
engine/         Session engine: sensors, detection, calibration, intervention, safety, audio, haptics
feature/        Compose screens: onboarding, home, grounding, guardian, insights, settings, support
wearable/       Wear OS companion (phase 5)
benchmark/      Macrobenchmarks
testing/        Shared fakes and synthetic signal streams
build-logic/    Gradle convention plugins (grounding.*)
docs/           Team documentation and the source specs
```
