# Play Cove while the phone stays locked

Set up the playback control and optional **Stop Cove** control while the phone is unlocked. In **Cove → Menu**, choose **Spatial** or **Centered**, a comfortable volume and a duration. Try the sound once. A fresh locked start plays chimes without spoken prompts. **Silent** and **Taps** stay quiet.

## iPhone with iOS 18 or later

1. Hold the Lock Screen and choose **Customize → Lock Screen**. Authenticate for setup if asked.
2. Remove one of the lower controls, tap **+**, find Cove and choose **Play Cove**. Add **Stop Cove** in the second slot if you want a dedicated stop action. Tap **Done**. Both are also available in Control Center.
3. When the phone is locked, press and hold **Play Cove**. Use the system media controls to pause or resume. Press and hold **Stop Cove** to end.

**Open and Start Cove** opens the app and can ask you to unlock. The Home Screen widget is still called **Start Cove**. **Play Cove** runs only the audio action. See [Apple’s Lock Screen guide](https://support.apple.com/guide/iphone/make-your-iphone-your-own-iphefb3daa42/27/ios/27) and [the authentication policy used by the audio action](https://developer.apple.com/documentation/appintents/intentauthenticationpolicy/alwaysallowed).

## Android

If you turn on **Tap along with chimes**, Android can vibrate alongside the chimes. The separate **Taps** mode does not start from a locked tile.

1. Swipe down twice, tap **Edit** (the pencil) and add **Start Cove** and **Stop Cove** near the top of Quick Settings. This is separate from the Home Screen widget.
2. From the locked screen, swipe down to Quick Settings and tap **Start Cove**. If the panel stays open, swipe up to return to the lock screen.
3. Tap **Stop Cove** in Quick Settings to end the session. Alternatively use **Pause**, **Play** or the square **Stop** on the Cove media card. A repeated Start during playback keeps your place. The app keeps the controls available for up to five minutes during a normal pause.

If Cove pauses to ask you to check the audio output, the current card keeps **Stop** available and blocks **Play**. Unlock and check the output in Cove before continuing. After Stop, a new tap starts a new session. An old media card cannot control it.

On Android 15 and later, a brief Stop button may appear while Cove starts audio. The system media card takes over when playback advances. The Stop button has no settings, navigation or session details. The app never requests dismissal of the lock screen. See [Quick Settings](https://developer.android.com/reference/android/service/quicksettings/TileService) and [Android audio focus](https://developer.android.com/media/optimize/audio-focus).

## What stays protected

- **Anyone holding the phone can press these controls.** Sound can play through the speaker, including when the ringer is muted. Remove the control if you want to restrict access.
- A new locked start cannot authorize speech. A session already started in Cove can still use its previously confirmed headphones. An interruption or changed output can require you to unlock and review the session.
- After restarting the phone, unlock once first. Device policies and lock-screen settings can limit access. If playback is blocked, Cove does not save a start request to play when you unlock.
- Opening the app and changing settings still follow the phone’s normal unlock rules.

## Verification

For a reproducible Android test and the remaining hardware checks, see [the locked playback test](../tools/locked-playback/README.md). For iOS, open [Cove.xcodeproj](../ios/Cove.xcodeproj), run the Cove tests including [LockedPlaybackTests](../ios/CoveTests/LockedPlaybackTests.swift), and check the control on a passcode-locked iPhone before release.

### Android activity and media service

Run [PlaybackLifecycleTest](../app/src/androidTest/kotlin/com/example/grounding/app/service/PlaybackLifecycleTest.kt) separately from the PIN test. Use one fresh, unlocked Android 15 emulator named `CoveControlsQA` with `-no-audio` and no saved Cove options. Check that all other emulators, simulators, Previews and test clones are off. Set `ANDROID_SERIAL` to this disposable emulator only.

```sh
./gradlew --offline --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s "$ANDROID_SERIAL" shell am instrument -w -e coveControls true \
    -e class com.example.grounding.app.service.PlaybackLifecycleTest \
    com.example.grounding.test/androidx.test.runner.AndroidJUnitRunner
```

The tests use the tile’s private activity, real notification actions and Android media controls. They check repeated launches, recreation, interruptions, stale controls and teardown. One case supplies Android’s history flag to simulate restoring a tile launch from Recents without saved state. Only a fresh tap should start playback. These checks do not measure sound at the ear.

To check the timeout separately, start from Quick Settings and pause. Confirm the same position just before five minutes, then confirm the service and media session disappear without restarting. Shut down and remove the disposable emulator after testing.
