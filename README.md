# Cove

Cove is a short, offline grounding exercise for moments when it feels hard to decide what to do next. Tap the sun to start a 90-second session. Follow a chime, notice a physical detail or color, then listen to the room. A session ends on its own. You can pause, repeat a step, skip ahead, switch to silence or stop at any time.

[Apple Watch demo](ios/Evidence/Cove-Demo.mp4) · [Evidence brief](ios/Evidence/Cove-Evidence.docx) · [Timing study](ios/Evidence/README.md) · [Device checks](docs/mobile-checks.md)

| Android phone | iPad | iPhone Duo open |
|---|---|---|
| ![Android start screen](docs/screens/android-phone.png) | ![iPad start screen](docs/screens/ipad.png) | ![Cove on the iPhone Duo inside screen](docs/screens/iphone-duo-open.png) |

## Try it

Choose a duration of 30, 90 or 180 seconds. Select Spatial for directional chimes, Centered for chimes straight ahead, Taps for vibration on supported hardware or Silent for text. Choose hands, feet or color as the second prompt. Speech requires confirmation on an eligible headphone route. Start at a low volume. Chimes may play over the built-in speaker. Feedback changes the closing message and is discarded when you leave.

| Platform | Quick start | Run the project |
|---|---|---|
| iPhone and iPad | The sun, Siri or Shortcuts. On iPhone you can also start from a paired Apple Watch. | Open [Cove.xcodeproj](ios/Cove.xcodeproj) in Xcode and run **Cove** on iOS or iPadOS 17+. See [Apple setup](ios/README.md) for the companion. |
| Android | The sun or the **Start Cove** Quick Settings tile. Quick start also offers optional playback notification controls. | Open the repository root in Android Studio with JDK 17 and Android SDK 35. Run **app** on API 29+. |

Audio can continue with the screen locked. Text and taps pause when the app leaves the foreground. Support opens an offline list of resources. Calls and texts require a separate user action and phone service. No login, microphone, live sensor monitoring or always-on setup is needed. Cove does not diagnose, detect or treat episodes. The tests check app behavior and timing. There is no clinical efficacy result.

## How the platforms stay aligned

- The [Swift score](ios/Shared/CuePlan.swift) defines the chimes used on Apple devices. [Render the Android audio](tools/render-android-cues.sh) on a Mac with Xcode and FFmpeg after changing the score. Keep [Android cue timing](core/model/src/main/kotlin/com/example/grounding/core/model/CovePlan.kt) in sync and run the [checks](docs/mobile-checks.md).
- SwiftUI and Compose choose layouts from the space the window actually has. Wide windows put playback beside the controls. Android uses reported folding features for separate panes, including dual hinges. [See the three-panel preview](docs/screens/android-trifold.png).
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
