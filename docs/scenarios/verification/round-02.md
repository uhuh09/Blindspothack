# Round 02 verification · Stop the exercise you selected

**A5 accepted locally on iPhone and Android, 13 December 2026.** A Stop action already attached to exercise A ends A even after Pause, Resume, a seek, interruption or an output warning. It leaves a completed exercise’s feedback and a replacement exercise B alone. Replaying the same foreground Start or Resume after Stop produced no new playback in the checks. The visible controls and the number of selections stay the same.

## What changed after independent review

1. **Reproduce the original failure.** Retain Home or Menu Stop while A is playing. Pause A or start an identical B, then invoke the retained action. On iPhone it could become Resume or Start. On both platforms it could stop B. Coder 3’s initial regressions had 11 failures on each platform. The first prototype passed all 16 Android and 13 Swift checks in isolation.
2. **Reject the first prototype as a complete solution.** Senior Coder 2 kept both Menu actions from a pause at 8.15 seconds. Resume continued from 8.15. Stop ended playback. Replaying that same Resume restarted both phones from zero. A retained Android Play also resumed chimes on a simulated speaker after a headphone warning. Four other failures involved callbacks injected during an update, with no demonstrated equivalent user gesture. The revised code protects those transitions too.
3. **Check the rendered Android controls.** The tests above retained app handlers. I also captured the click action published by the actual Compose accessibility node. After Pause, replaying the old Home Stop could dispatch the new Resume even when the underlying app handlers passed. Binding the published action to the displayed handler fixed this second failure. The screen still uses the same touch controls, labels, roles and layout. In a separate replay of four retained Home and Menu actions, the original and the intermediate build both failed all four checks. The final build passed all four. The intermediate Menu result varied across runs.

The [iPhone session](../../../ios/Cove/Session.swift) keeps the exercise identifier for Stop and checks the current update when handling Play or Resume. [Android Home](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeUiState.kt) carries the exercise identifier across playback attempts and checks the state that offered Play. [Android playback controls](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt) publish the corresponding accessibility action. The [Menu and Settings](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveSettings.kt) dismiss only for an accepted Stop. The prior text-size changes, shortcut controls, Watch and media controls remain in place.

## Evidence

Independent checks use real state transitions and extracted handlers with invented events, simulated output and a record of dismissal requests. I reran the same assertions against the local baseline, the prototype and the integrated code. Each column shows passes out of the same set.

| Independent controls | Before | First prototype | Integrated |
| --- | ---: | ---: | ---: |
| Android | 28/50 | 45/50 | 50/50 |
| Swift | 17/39 | 35/39 | 39/39 |

These controls overlap the project suites. They cover deliberate Play, repeated inputs, preserving position, interruption, changed output, Silent, Taps, late cues, immediate Stop, completion and replacement. The independent assertions stayed fixed. Only the extraction of the new button handlers changed.

* **Android** · 176 unit tests and 45 tests on one muted Android 15 emulator passed without skips. Three [new interface regressions](../../../app/src/androidTest/kotlin/com/example/grounding/app/SessionLayoutTest.kt) failed on the original and passed in the checkout. They replay Home Stop across Pause and replacement, and Menu Resume and Stop against a paused replacement. [20 Home regressions](../../../feature/home/src/test/kotlin/com/example/grounding/feature/home/ForegroundStopTest.kt) are included in the unit total. The debug build and formatting passed. Lint found zero errors, 69 warnings and one informational item.
* **Android Settings** · A separate stress check sometimes lost the Settings screen when starting and pausing in rapid succession. That run could not evaluate Stop. With the paused states rendered explicitly, the original Settings Stop ended B. The corrected action left B paused and a fresh Stop worked. The rapid navigation sequence remains unverified.
* **iPhone** · The Xcode connection opened this checkout’s `ios/Cove.xcodeproj` with scheme `Cove`. Listing destinations and building timed out. Local Xcode built and launched the same project on one iPhone 18 Pro simulator. All 67 project tests passed, including 12 [new session tests](../../../ios/CoveTests/ForegroundStopTests.swift). A separate Mac run passed 15 checks including three with simulated output. Xcode flagged 17 potential interface delays from audio calls on the main thread.
* **iPhone interface** · Five distinct checks passed. Silent playback finished naturally at 30 seconds, the paused timer held through rotation, Menu Resume followed by Stop returned home and Stop stayed reachable with the largest text. The automated Home command initially left Cove visible. Opening the simulator’s Settings app put Cove in the background without changing settings. On returning, the timer stayed paused and Menu Stop worked. The failed Home attempt is recorded separately.

## What this means for Riley

With Cove already open and configured, Start takes one selection and Stop takes one while playing. After a pause, the main button offers Resume. Stop takes two selections through Menu, or one if Menu is already open. A person limited to the main control can still be unable to reach paused Stop.

An action first delivered to a newly drawn button may take that button’s current meaning. The replay tests cover an action that Cove had already supplied. Switch scanning, VoiceOver and TalkBack timing, physical audio cutoff, Bluetooth routing and felt taps remain unverified. This round did not change locked playback, remote End, P5 announcements or U5 timing. The next scheduled round is due for new cases.
