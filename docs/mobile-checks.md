# Cove mobile verification

These checks cover software behavior. They do not measure symptom relief or establish whether any particular exercise will help someone.

For the current recordings, see [acoustic playback checks](acoustic-audio.md#verification). The earlier device screenshots and timing studies below predate this sound change.

## 13 December 2026 · Watch comparisons and timed taps

- The unsigned Release build for iPhone and its embedded Watch and widget targets compiled. This exercised compilation of the physical HealthKit and Core Motion adapter. Xcode still warns about synchronous audio-session work in phone tests.
- All 103 iPhone simulator tests passed. They include 14 tests for activity and pulse comparisons, interrupted streams, opposing labels with identical inputs and one-use timer behavior.
- All seven Watch simulator UI tests passed. A scripted resting change and steady walk produced no question or playback. The results appeared only after **Review & end**. The 30-second timer started a wrist exercise and **End** returned to idle. Cancelling the one-minute timer also returned to idle. The other tests cover manual start during observation, the home controls, menu controls and the private check-in.
- The [paired synthetic replay](pulse-check.md#reproducible-counterexamples) produced the same results for both interpretations of 12 invented inputs. The Watch UI uses invented data in Debug on the simulator. No physical sensor delivery, haptic behavior or episode detection accuracy was established. No Android code changed in this iteration.

## Earlier build · 13 December 2026 · iPhone, Android and Pulse check

Code tested on the branch at [5f516ca](https://github.com/uhuh09/Blindspothack/commit/5f516cab6ca079e93682d892a4cb12053ce96c7a).

- Xcode passed 101 iPhone simulator tests including phone-only check-in isolation, stale controls and locked Stop. The unsigned device Release build compiled the phone, widget and Watch targets. Xcode flagged synchronous audio session work on the main thread. Activation latency still needs hardware measurement.
- Four Watch simulator UI tests passed using invented data and manual inputs. They covered asking first, enabling one automatic wrist exercise, cancelling the countdown, and starting from a manual check-in. The [current Pulse check](pulse-check.md) has retired the sensor-triggered question and automatic start.
- Android passed 178 local tests and 46 tests on the Android 15 emulator. One initial playback test timed out during a System UI stall. All ten playback tests passed on a fresh run of the group. The other suites passed 30 app tests and six Home voice tests. Lint reported 69 warnings and zero errors.
- A separate Android UI walkthrough opened **Menu → Check in → Unsure → Start taps**, observed the active session and second prompt, then chose **Stop session** and saw **Start session** again.
- The emulator had host audio disabled. These results cannot verify sound leakage, vibration strength, real locked controls, Watch sensor timing or accuracy. Check Bluetooth disconnects and verify that pressing Stop immediately prevents further output on real devices.

## Earlier home screen and saved choices checks

- [iPhone 18 Pro](screens/cove-iphone-home.png) · All 27 Cove tests passed in Xcode. The simulator showed the logo, Menu and Start at launch, including at the largest accessibility text size. Silent mode and the selected second cue survived relaunch.
- [Android phone](screens/cove-android-home.png) · The debug builds and formatting checks passed. All 11 local Home tests, six Home device tests and five app device tests passed on their respective targets. Additional checks covered cold starts, 200% font scale in a narrow window and landscape on an API 35 emulator.

### Check the experience

1. At launch, check that the logo and menu are at the top and that **Start** is the only other item on the lake. The only two tappable items are **Menu** and **Start**.
2. In **Menu**, choose 30 seconds, Silent and the Color cue under **Settings**. Close the menu, quit the app and launch again. Check the saved choices. Voice confirmation should be off.
3. Tap **Start** once. The same button should become a square Stop symbol. Open **Menu** to read the cue. Tap **Next** to see the color prompt. Check Pause, Done, Resume and Stop. Start a second time and let it finish. The lake should show **Start** again.
4. Check that **Support** and **How it works** open from **Menu** and that returning from each keeps the menu available. Repeat with larger text.

### Check the latest choices after closing Cove

Use a disposable installation and end the app process between checks. Keep its local storage intact.

1. Choose **3 minutes** and **Centered**. In Settings, lower the sound level and immediately tap **Feet**. Check that the level stays where you set it. Turn off **Chime ripples** on iPhone. Turn on **Tap along with chimes** in Quick start on iPhone or Settings on Android. Quit with the panel still open.
2. Reopen Cove. Check that all choices remain selected, voice is off and the exercise waits for Start. Change the duration to **30 seconds** and the mode to **Silent**. Select **Color** and turn off the taps switch. Turn ripples back on on iPhone. Leave the volume alone.
3. Close and reopen Cove. Check that the earlier volume remains and the other choices match the second setup. Tap **Start**, open **Menu** and tap **Next**. The second prompt should be **Find a color.**
4. Stop, quit and reopen. Cove should offer a fresh Start with the same settings and no previous progress or feedback.

On Android, [the screen test](../app/src/androidTest/kotlin/com/example/grounding/app/SessionLayoutTest.kt) invokes the volume and Feet controls before the screen redraws. The old callbacks reset 24% to 38%. [The Home test](../feature/home/src/test/kotlin/com/example/grounding/feature/home/WidgetResumeTest.kt) checks that the next Start uses all five saved options after Home is recreated. Headphone approval and exercise feedback stay out of storage.

### Android session controls and Support

On a muted Android 15 emulator, 10 of the 16 [layout checks](../app/src/androidTest/kotlin/com/example/grounding/app/SessionLayoutTest.kt) failed on the previous working files. All 16 passed with the fixes. The tests render the app at specified sizes and supply simulated hinges. Dimensions below use Android layout units (dp).

- With text at 200% in a 200 × 180 window, the space available to scroll grew from 0 to 110 dp. Scroll to **Pause**, use **Done** and **Resume**, then check that **Menu → Stop session** ends playback. The heading scrolls when it cannot fit beside the fixed controls.
- After scrolling and pausing in a 297 × 602 window, Android exposed a 48 × 48 Stop button to accessibility services. Previously it exposed only 48 × 35. Activating that button returned to Start.
- Check a book fold, tabletop fold and two hinges, including right-to-left layouts. The control must stay inside the selected pane. The tests also cover wide windows, **Next** with the Color cue, **How it works**, and returning from **Support** while paused.
- In Support, scroll to each contact button without activating it. Check its accessible label and verify that the complete number stays together. Neither calls nor messages are part of the test.

To repeat just the layout checks, follow the single-device setup below and use a disposable Android emulator with the project dependencies cached.

```sh
./gradlew --offline --max-workers=2 :app:connectedDebugAndroidTest \
    -Pandroid.testInstrumentationRunnerArguments.class=com.example.grounding.app.SessionLayoutTest
```

These checks cover the Android controls and the bounds reported to accessibility services. Screen reader speech, physical hinge placement and iPhone layout remain unverified in this pass.

## Earlier checks

The following results and screenshots describe earlier builds. They predate the simplified home screen.

| Target | Check | Observed result |
|---|---|---|
| SwiftUI on iPad Pro 11-inch (M5) simulator | Run the Cove test target | 13 tests passed, covering PCM and recording playback, cue scheduling, command freshness, mode selection, interruptions, window choices and background behavior. |
| iPhone 18 Pro simulator | Build, launch and run the expanded Cove test target | All 15 tests passed. While the phone was in the background, simulated Next and Repeat commands left Silent and Taps paused. Stop still ended the session. |
| iPhone Duo simulator | [Cover](screens/iphone-duo-closed.png) and [inside](screens/iphone-duo-open.png) | A single stack on the cover changes to playback on the left and options on the right. The initial fold captures predate the Support button. |
| Android API 35 emulator | [Phone](screens/android-phone.png), [landscape](screens/android-landscape.png), [tablet](screens/android-tablet.png) and [large text](screens/android-large-text.png) | Playback state survived resizing. A 297 dp window at 150% font scale allowed scrolling to all settings without clipping the prompt. |
| Android Quick Settings | Add **Start Cove**, then tap it from the expanded shade | The [session](screens/android-active.png) started and the foreground media playback service ran. Opening Support paused playback. |
| Kotlin JVM and Android local unit tests | Run the six test tasks below | All 69 passed. Tests cover interrupted startup, Stop, headphone changes while paused and invalid saved options. The layout suite checks pane bounds at 126 width and height combinations, plus synthetic tabletop folds, narrow splits and two hinges in both orientations. |
| Android API 35 emulator | Run the five Home tests with Android preferences and simulated audio routes | All five passed. A stale confirmation or settings edit could not turn voice on after a headphone change. A new Home screen loaded the saved duration with voice off. |
| Android API 35 emulator | Open a build with an obsolete sound mode, then install the updated build over it | The original build crashed. The updated build opened in Silent mode with the same saved values. Quick Settings started a 30-second session without starting the audio service. Both Silent and Taps stayed paused after leaving and reopening Cove. |
| Compose preview on Android API 35 | Supply two vertical creases, then a horizontal crease | The [three-panel view](screens/android-trifold.png) separates instructions, playback and settings. The [tabletop preview](screens/android-tabletop.png) puts playback above the controls. These are simulated fold coordinates. |

## Repeat the checks

Use one test device at a time. Before starting a device, check the regular iOS simulators, Xcode Previews, test clones and Android emulators. Reuse the running device or shut it down before switching. Disable parallel simulator testing.

For Apple devices, open [Cove.xcodeproj](../ios/Cove.xcodeproj), select **Cove** and an installed simulator, then use **Product → Test**. Run the app on the iPhone Duo simulator and change its fold state. Resize an iPad window with a session paused and confirm its time stays put. The [paired Watch trials](../ios/Evidence/README.md) describe how the earlier wrist timing experiments were run.

For Android, use JDK 17 and Android SDK Platform 35. Set `ANDROID_HOME` or put `sdk.dir` in a local `local.properties`. From the repository root, run

```sh
./gradlew --max-workers=2 :app:assembleDebug \
    :engine:intervention:test :engine:safety:test :engine:detection:test \
    :engine:audio:testDebugUnitTest :feature:home:testDebugUnitTest :feature:support:testDebugUnitTest
```

To test the Home screen's saved options and voice confirmation, start a disposable API 35 emulator and run the following with only the test emulator connected. The tests use a separate test package and simulated outputs. The first run may need to download the Android test tools.

```sh
./gradlew --max-workers=2 :feature:home:connectedDebugAndroidTest
./gradlew --max-workers=2 :app:connectedDebugAndroidTest
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. For a reproducible fold check, open [CovePreviews.kt](../feature/home/src/debug/kotlin/com/example/grounding/feature/home/CovePreviews.kt) in Android Studio. Run each preview independently. In the installed app, AndroidX WindowManager supplies the physical folding features. If a device omits the creases, the app falls back to its available window dimensions. The layout can only avoid hinges it knows about.

## Before a hardware demo

- Check a real Samsung foldable with one and two hinges, including partially open, rotated and split-screen windows. Confirm Android reports the expected folds and try a session across a posture change.
- Test the headphone route and Bluetooth handoff with speech disabled first. Changes in the actual output path can race operating-system callbacks. Check real haptics and perceived chime timing on each device. The headless Android emulator was used without sound output.
- On Android, check a paused guided session with wired, USB and supported Bluetooth headphones. Try reconnecting the same pair, swapping pairs and switching between already-connected devices. Reconnection must leave playback paused. Try Resume, Quick Settings, Next and Repeat separately. After a change, check that no speech plays until you end the session and confirm the new connection. Also verify that pausing and resuming with unchanged headphones keeps the original confirmation.
- Check lock-screen controls, interruptions, accessibility text sizes and background behavior on hardware. Test the Watch with its paired iPhone. The Android debug build does not include a Wear OS companion.

The offline Support screen lists the [US 988 Lifeline](https://988lifeline.org/), [Canada’s 9-8-8](https://988.ca/), [Crisis Text Line](https://www.crisistextline.org/) and [Kids Help Phone](https://kidshelpphone.ca/need-help-now-text-us). The lists are region-specific and do not adapt to location. No call or message was placed during testing.
