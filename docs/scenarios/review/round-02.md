# Round 02 · Which session should Stop end?

## Late review results · 13 December 2026

All six reports have been reconciled with the working files. The three original findings informed the [completed A5 verification](../verification/round-02.md). The platform reports returned after that decision. These source checks add no test runs. The [round record](../improvement.md#round-record) keeps Round 02 closed and leaves Round 03 cases for a later run.

* **A5** · Stop already targets the displayed exercise. After an ordinary pause the primary action is Resume. Menu → Stop session takes two selections from Home. The [Android Menu button](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt) is a separate target. A fixed scan count or inability to reach it with a single switch is unverified. If testing an extra Stop action on pause, reuse [panelStop](../../../ios/Cove/Session.swift) and [stopClick](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeUiState.kt). Require it to end paused A without resuming and leave a replacement B alone. [Apple](https://developer.apple.com/videos/play/wwdc2020/10019/) and [Android](https://developer.android.com/develop/ui/compose/accessibility/semantics#custom-actions) support named actions. Check [Auto-select](https://support.google.com/accessibility/android/answer/6395627?hl=en) separately before counting any shortcut as reachable.
* **P5** · The returned Android claim that Silent puts the instruction on Stop conflicts with [the button code](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt). Its value is a message or mode and duration. [Prompt](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeScreen.kt) supplies the separate Menu text. On iPhone, [Session](../../../ios/Cove/Session.swift) now keeps the Silent value steady and supplies no automatic cue to [Shore](../../../ios/Cove/Shore.swift). Compare stationary focus at 30 and 60 seconds with deliberate Menu reading. Actual speech and braille output remain unverified.
* **U5** · Keep explicit Resume and the late-poll check below. [Retry End](../../../ios/Wrist/WristSession.swift) now requires a fresh press for the outstanding exercise. A request sent at 18 seconds and processed at 22.1 exceeds the [four-second limit](../../../ios/Shared/CuePlan.swift). Local wrist silence cannot confirm phone cutoff. A retry must leave a replacement exercise alone. Delivery, felt taps and cutoff timing remain unverified.

## Original review before integration

**Verify A5 next.** A delayed Stop could start sound on iPhone or end a newer exercise on either phone. It would reverse the user’s intent. P5 remains a privacy risk with no measured disclosure. U5 predicts a 25 ms timing difference in one example. The [combined brief](../access/round-02.md) and [case corrections](../improvement.md#round-02-case-notes) describe the fictional situations.

## A5 · Keep Stop attached to the exercise

From unlocked Home, start a 30-second Centered exercise A. Retain the action Cove attached to Stop while A was playing. Invoke that same action after each transition below, starting from a fresh setup each time. Repeat with Menu Stop. These are source predictions and proposed checks.

| When A’s Stop arrives | iPhone main button today | Android main button today | Required result |
| --- | --- | --- | --- |
| Ordinary pause | Resumes A | Ends A | End A immediately |
| Pause with an audio warning | Opens Menu | Ends A | End A without playing sound |
| A completed | Starts playback | Clears the outcome | Preserve completion and feedback |
| B started deliberately | Ends B | Ends B | Leave B and its controls alone |
| A paused and resumed | Ends A | Ends A | Still end A immediately |

* **iPhone** · [Landing](../../../ios/Cove/Landing.swift) displays a saved action but asks [Session](../../../ios/Cove/Session.swift) to choose again when pressed. [Menu Stop](../../../ios/Cove/Panel.swift) calls home directly. The exercise keeps `snapshot.sessionRevision` while `snapshot.revision` changes on each update.
* **Android** · [Home](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt) and [Menu](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveSettings.kt) send an unqualified End. [HomeViewModel](../../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeViewModel.kt) clears feedback before dispatch. The [coordinator](../../../engine/intervention/src/main/kotlin/com/example/grounding/engine/intervention/InterventionCoordinator.kt) assigns a new `Active.sessionId` on successful Resume. Its `playbackRevision` spans the exercise. Matching only the attempt ID would break the last row.

**Candidate fix** · Save the Stop action and exercise identity together when drawing the control. Check that the same exercise is active before ending it, clearing feedback or closing Menu. Input first received on a newly displayed Start or Resume remains that action.

**Controls for verification** · Require one start for a deliberate new Play, no second session on repeated Play, and the same position on ordinary Resume. Keep output review after headphone changes. Deliver Stop twice, including after an interruption, then deliver a late timer. Require immediate shutdown, zero unintended starts or resumes and no later cues from A. Include Silent and Taps. Leave the existing buttons in place.

## What the three platform reviews add

* **Research 1 · Apple** · [Switch Control](https://developer.apple.com/videos/play/wwdc2020/10019/) can expose a named action. It cannot establish Riley’s scan time. For P5, filtering the button’s accessible value alone leaves [automatic requests](../../../ios/Cove/Shore.swift) intact. With VoiceOver active and the guide off, the proposal requires zero automatic [announcements](https://developer.apple.com/documentation/uikit/uiaccessibility/notification/announcement) requested at 30 and 60 seconds in Silent. Keep the button value steady, Menu cues readable and ordinary Centered announcements unchanged.
* **Research 2 · Android** · [Compose actions](https://developer.android.com/develop/ui/compose/accessibility/semantics#custom-actions) depend on [Switch Access settings](https://support.google.com/accessibility/android/answer/6395627?hl=en). Auto-select can bypass the menu. Keep Menu Stop and ordinary Resume. [Braille can also appear onscreen](https://support.google.com/accessibility/android/answer/3535946?hl=en). Neither platform establishes speech or privacy from labels.
* **Research 3 · Watch and Taps** · Press End at 18 seconds. [Watch](../../../ios/Wrist/WristSession.swift) stops local taps immediately. A [missing reply](https://developer.apple.com/documentation/watchconnectivity/wcsession/sendmessage%28_%3Areplyhandler%3Aerrorhandler%3A%29) with no other confirmation gives a nominal warning at 26 seconds, possibly sooner on error. Reconnecting at 27 seconds does not restore [End](../../../ios/Wrist/CoveWatch.swift) for the same unconfirmed exercise. Check the phone. A lost reply alone cannot establish continued playback. A confirmed End at 18.2 seconds should leave both idle. Defer retry controls.
* **U5 · Timing** · For Taps, a 22.260-second cue after Resume at 57 is due at 57.285 if the last saved position was 21.975. Stop at 57.200 must prevent the request. [Vibration calls](https://developer.android.com/reference/android/os/Vibrator) cannot confirm felt taps.

**Handoff** · Next run only. Reproduce with a failing test of the actual action, then compare a reversible isolated change against independent controls. If the app cannot retain the original action under test, report that limit. A simulated callback alone cannot prove how a switch delivers input. No app changes, builds or device tests in this review. The Xcode connection closed on both project open and scheme lookup. The source review used the local files on `ios/cove`.
