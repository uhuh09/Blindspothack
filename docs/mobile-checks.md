# Cove mobile verification

## What ran

These checks cover software behavior. They do not measure symptom relief or establish whether any particular exercise will help someone.

| Target | Check | Observed result |
|---|---|---|
| SwiftUI on iPad Pro 11-inch (M5) simulator | Run the Cove test target | 13 tests passed, covering PCM and recording playback, cue scheduling, command freshness, mode selection, interruptions, window choices and background behavior. |
| iPhone Duo simulator | [Cover](screens/iphone-duo-closed.png) and [inside](screens/iphone-duo-open.png) | A single stack on the cover changes to playback on the left and options on the right. The initial fold captures predate the Support button. |
| Android API 35 emulator | [Phone](screens/android-phone.png), [landscape](screens/android-landscape.png), [tablet](screens/android-tablet.png) and [large text](screens/android-large-text.png) | Playback state survived resizing. A 297 dp window at 150% font scale allowed scrolling to all settings without clipping the prompt. |
| Android Quick Settings | Add **Start Cove**, then tap it from the expanded shade | The [session](screens/android-active.png) started and the foreground media playback service ran. Opening Support paused playback. |
| Kotlin JVM and Android local unit tests | Run the six test tasks below | All 47 passed. The layout suite checks pane bounds at 126 width and height combinations, plus synthetic tabletop folds, narrow splits and two hinges in both orientations. |
| Compose preview on Android API 35 | Supply two vertical creases, then a horizontal crease | The [three-panel view](screens/android-trifold.png) separates instructions, playback and settings. The [tabletop preview](screens/android-tabletop.png) puts playback above the controls. These are simulated fold coordinates. |

## Repeat the checks

For Apple devices, open [Cove.xcodeproj](../ios/Cove.xcodeproj), select **Cove** and an installed simulator, then use **Product → Test**. Run the app on the iPhone Duo simulator and change its fold state. Resize an iPad window with a session paused and confirm its time stays put. The [paired Watch trials](../ios/Evidence/README.md) describe how the earlier wrist timing experiments were run.

For Android, use JDK 17 and Android SDK Platform 35. Set `ANDROID_HOME` or put `sdk.dir` in a local `local.properties`. From the repository root, run

```sh
./gradlew --max-workers=2 :app:assembleDebug \
    :engine:intervention:test :engine:safety:test :engine:detection:test \
    :engine:audio:testDebugUnitTest :feature:home:testDebugUnitTest :feature:support:testDebugUnitTest
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. For a reproducible fold check, open [CovePreviews.kt](../feature/home/src/debug/kotlin/com/example/grounding/feature/home/CovePreviews.kt) in Android Studio. Run each preview independently. In the installed app, AndroidX WindowManager supplies the physical folding features. If a device omits the creases, the app falls back to its available window dimensions. The layout can only avoid hinges it knows about.

## Before a hardware demo

- Check a real Samsung foldable with one and two hinges, including partially open, rotated and split-screen windows. Confirm Android reports the expected folds and try a session across a posture change.
- Test the headphone route and Bluetooth handoff with speech disabled first. Changes in the actual output path can race operating-system callbacks. Check real haptics and perceived chime timing on each device. The headless Android emulator was used without sound output.
- Check lock-screen controls, interruptions, accessibility text sizes and background behavior on hardware. Test the Watch with its paired iPhone. The Android debug build does not include a Wear OS companion.

The offline Support screen lists the [US 988 Lifeline](https://988lifeline.org/), [Canada’s 9-8-8](https://988.ca/), [Crisis Text Line](https://www.crisistextline.org/) and [Kids Help Phone](https://kidshelpphone.ca/need-help-now-text-us). The lists are region-specific and do not adapt to location. No call or message was placed during testing.
