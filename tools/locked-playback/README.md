# Locked playback verification

See [setup and controls](../../docs/locked-playback.md) for the phone instructions.

## Android 15

The opt-in [probe](androidTest/LockedPlaybackProbe.java) runs in the Home module's test process so the test runner never brings Cove to the foreground. The [Gradle setup](qa.gradle) applies only to the command below. Neither the probe nor its system inspection commands are part of the app.

Use one fresh, disposable, English-language Android 15 emulator named `CoveLockedQA`, started with `-no-audio` and no personal accounts. Check that all Apple simulators, Previews, test clones and other emulators are off before starting it. The test checks the emulator name, operating system and secure lock before interacting with system controls.

From the repository root with JDK 17, the Android SDK and platform tools configured, build and install both packages. Set `ANDROID_SERIAL` to that emulator's serial. Do not use a physical device for this test.

```sh
./gradlew --max-workers=2 :app:assembleDebug :app:testDebugUnitTest :app:spotlessCheck :app:lintDebug
./gradlew --max-workers=2 -I tools/locked-playback/qa.gradle :feature:home:assembleDebugAndroidTest
adb -s "$ANDROID_SERIAL" install -r app/build/outputs/apk/debug/app-debug.apk
adb -s "$ANDROID_SERIAL" install -r feature/home/build/outputs/apk/androidTest/debug/home-debug-androidTest.apk
adb -s "$ANDROID_SERIAL" shell cmd statusbar add-tile com.example.grounding/.app.service.GroundingTileService
```

Set a temporary screen lock in the test device's Settings. Keep the default audible plan and place **Start Cove** on the first page of Quick Settings. Start with no Cove activity or active session. Lock the device, wake the display and leave it on the locked screen. The probe never reads or enters a PIN.

```sh
adb -s "$ANDROID_SERIAL" shell am instrument -w \
  -e class com.example.grounding.feature.home.LockedPlaybackProbe \
  com.example.grounding.feature.home.test/androidx.test.runner.AndroidJUnitRunner
```

Expect `OK (2 tests)`. Both cases tap the real Quick Settings tile, then Pause, Play and Stop in System UI. The second case taps the tile twice. The probe checks that playback advanced, the pause position held, Resume kept that position and Stop removed the session. It checks the lock at each stage, allows only the short-lived Stop control during startup and waits for that control to leave. Shut down and remove only the disposable test profile after the run.

Android 15 denied audio focus to a service launched solely from a locked tile on the test image. Delaying the focus request did not fix it. The tile now uses a private playback activity for a fresh start on Android 15 and later. The activity accepts a single recent tap, checks the output again and hands off to system media controls. It never dismisses the keyguard. Only its own task removal is ignored by the service. Removing the main app still stops playback.

## iPhone and hardware checks

Use the [Cove scheme](../../ios/Cove.xcodeproj) with [LockedPlaybackTests](../../ios/CoveTests/LockedPlaybackTests.swift). Verify that Play Cove runs in the background, the app-opening action requires authentication, repeated Play preserves position, interrupted playback requires review and muted modes remain quiet. The simulator tests call the intent directly.

On authorized hardware, check the actual locked gesture with biometrics inactive, speaker volume, headset changes while playing and paused, interruption recovery, a first launch after reboot and a device that restricts lock-screen access. Verify that unlocking later never triggers a delayed start. Device policies and media control layouts vary.
