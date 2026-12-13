# Cove access and playback review

The practical question for each round is whether someone can reach their saved exercise and end it when their attention, speech, movement or surroundings change. Keep the approved Home screen simple. Count actions from the phone's actual starting state, including unlocks, and describe any earlier setup separately.

## How a round works

Orchestrator checks the current checkout and work in progress first. Resume outstanding checks before adding work. Give each issue an owner and a short, unique case ID. Recheck older findings against current code. Keep one shared entry per round here with links to the evidence. Never edit a different owner's draft to complete a handoff.

1. **USEAGENT 2 and 3** each trace a short fictional day. Vary capabilities, severity, context, equipment and the type of barrier. Pair each with an ordinary situation that could look the same to the device. **USEAGENT 1** adds an access case and hands all three to the six reviewers in one brief. Include what someone can still do, their saved choice, the route to Play and Stop, the friction, the smallest reproducible failure and a measurable pass condition. Label assumptions. Keep personal data out.
2. **Hole finder, Hole finder 2 and Hole finder 3** separately try to break access, privacy and reliable operation. Trace the full journey on both platforms. Include misuse and counterexamples such as a delayed second tap or a removed headset. Give a reproducer and the least intrusive improvement. Distinguish observed failures from source-only risks.
3. **Research 1, 2 and 3** examine native Apple access, Android access and cross-device signals respectively. Verify capability, restrictions, accessibility, privacy, timing and alternatives against primary sources. Prefer a deliberate action already supported by the system if that resolves the problem. Include one way to disprove each proposal.
4. **One of Coder 1–5** takes the highest-impact unowned issue. Reproduce it in a small test before trying a reversible fix. Keep experimental code isolated. **A different Senior Coder** reruns the test and simulates new counterexamples. Require expected failures on the original behavior and passing controls. Preserve a reproducible command or fixture. Give failed, inconclusive and unsupported cases as much weight as passes.
5. **Orchestrator** checks the combined work. Integrate only verified usability fixes locally, retest adjacent paths and record remaining limits. Return failed proposals for revision. Keep the next review focused on unresolved problems. A real user must be able to stop the cycle.

## What counts as a pass

* Record the starting state, steps to request playback, result and steps to Stop. Check in-app, locked and remote entry where supported. Time actual output separately from state changes. A fake clock or a simulator cannot verify physical output.
* Test expected playback as well as silence. A second tap must not create a second session. A changed or unverified output must not silently switch a paused private session to a speaker. Never reuse a stale voice approval. Confirm that Stop wins over queued events, leaves no later cues and cannot end a different session. Show unavailability honestly.
* For sensor hypotheses, freeze the rule and success criteria before evaluation. Compare one, two and three checks on the same invented inputs. Keep labels out of the decision and separate development from independent evaluation. Include identical observations with different causes, quiet and moving cases, missing, stale and late readings. Count all scripted changes, misses, false offers per control hour, coverage, abstentions and delay from receipt. Do not reuse the reserved profiles in [the separate comparison](protocol.md).
* Agreement among checks does not establish that someone is dissociating. Experiments stay offline with synthetic data only. No monitoring, new permissions, health records, alerts, automatic playback or clinical claims. Manual Play and Stop remain independent.
* Keep the work local. Use connected Xcode for the project in this checkout and repository Gradle for Android. Only Orchestrator reserves a test device. Check ordinary simulators, Preview devices, test clones and Android emulators across the team before starting one. Never run a second device.

## Round record

| Round | Case handoff | Decision and evidence | Next check |
| --- | --- | --- | --- |
| 01 | [Access](access/round-01.md), [privacy](privacy/round-01.md) and [uncertainty](uncertainty/round-01.md). See the corrections below. | [Android retest and matched calls](verification/round-01.md) · 146 Android tests passed. The 30-second rule also flagged ordinary calls. | Await the locked iPhone Stop review and independent check of the new U4 example. Physical output remains unverified. |
| 02 | **Cases complete** · [Combined brief](access/round-02.md) with [source corrections](#round-02-case-notes) for [P5](privacy/round-02.md) and [U5](uncertainty/round-02.md) alongside A5. | **Review complete** · 13 Dec 2026, 06:05 Mountain. [Six findings and priority](review/round-02.md). A5 covers a delayed foreground Stop on both phones. | **[Verification complete](verification/round-02.md)** · Integrated A5 locally. Single-switch reachability remains open. |
| 03 | **Cases due** on the next scheduled run. | No cases or assignments started. | Use three new situations. |

### Round 01 source checks

**A4.** Test one saved mode at a time. [On iPhone](../../ios/Cove/Session.swift) the audio control ignores Taps and Silent. Repeated Play while playing is a no-op. Stop is a separate [media command](../../ios/Cove/MediaControls.swift). Its physical availability still needs testing. [Android’s locked tile](../../app/src/main/kotlin/com/example/grounding/app/service/GroundingTileService.kt) requests unlock for an inaudible plan or review warning. The tile is distinct from the Home Screen widget. There is no overlay permission in the [app manifest](../../app/src/main/AndroidManifest.xml). A person who cannot unlock or swipe cannot rely on a route requiring either action. Do not count it as a success. Do not add a surprise Stop to a repeated Play.

### P4 Android playback after Pause

A deliberate fresh Start may play chimes on the speaker. Choosing Spatial alone does not specify headphones only. [Play Cove on iPhone](../../ios/Cove/Session.swift) and [locked Android playback](../locked-playback.md) leave voice off for a fresh start. A second Play is not a Stop command. An iPhone route change arriving before the system warning remains untested.

On Android, the [widget and unlocked tile](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeViewModel.kt) used to resume any pause. A warning alone missed an unplug during an ordinary pause. The first fix also missed two changes between approval and the player starting. In separate tests the player received a request at 7,050 ms on the speaker and at 12,345 ms on the speaker or another headset of the same type.

* The [coordinator](../../engine/intervention/src/main/kotlin/com/example/grounding/engine/intervention/InterventionCoordinator.kt) keeps the approved output in memory across Pause. All shortcut resumes need the same attempt and output, with no review warning. The [player](../../engine/audio/src/main/kotlin/com/example/grounding/engine/audio/Media3GroundingPlayer.kt) checks the same connection again before playback. A mismatch leaves the session paused for review and clears voice. With the original output, two taps resumed once at 7,050 ms.
* The muted emulator also exposed a tap received before Stop that could become a fresh Start on the next screen update. [The activity](../../app/src/main/kotlin/com/example/grounding/app/MainActivity.kt) now drops a pending tap when the session changes. An interruption during preparation keeps the existing Stop available. An intent that first reaches Cove after Stop while idle is still a fresh Start.
* All 20 independent cases passed on the revised isolated copy, including the two late changes. The integrated checkout passed 147 Android unit tests including [16 widget cases](../../feature/home/src/test/kotlin/com/example/grounding/feature/home/WidgetResumeTest.kt), plus 26 tests on one muted Android 15 emulator. The debug build and formatting passed. Lint found 69 warnings and no errors.
* The [device tests](../../app/src/androidTest/kotlin/com/example/grounding/app/service/PlaybackLifecycleTest.kt) exercised the widget action, activity recreation, simulated output loss, repeat taps and Stop. The route swaps used fakes. Audio after the last system check, physical Bluetooth and speaker behavior, third-party launcher timing, PIN entry and older Android versions were not measured in this round. No new permissions or changes to the interface.

### U4 example check

Run `python3 -B tools/scenarios/test_call_pair.py -v` at the repository root. [The seven checks](../../tools/scenarios/test_call_pair.py) cover only the proposed call example. All passed locally. No reserved profiles were generated or scored.

* With a reference of 78 beats per minute, readings of 81 and 84 rise by three and six. Neither reaches the suggested increase of eight. A reading delayed by 80 seconds also fails the example's 60-second freshness rule.
* For a positive control, use 86 and 87, a stationary upright phone, and window ends at 30 and 60 seconds. With delays of five and eight seconds, the first possible decision is at 68 seconds. Identical readings in an ordinary call yield the same candidate. A missing or stale wrist reading prevents it.
* This is a counterexample to identifying the cause from agreement alone. The illustrated rule differs from both the [Android debug replay](../signal-replay.md) and [frozen comparison](protocol.md). It produces no user prompt or playback. Do not transfer accuracy figures between these experiments.

Run `python3 -B tools/scenarios/compare_call_checks.py` for the [separate 16-pair illustration](../../tools/scenarios/compare_call_checks.py). Four new invented profiles cross four arrival schedules. Each one-minute change has an ordinary twin with identical observations. Receipt freshness is a quality check. It supplies no independent evidence about symptoms.

| Required checks | Changes flagged / 16 | Missed | Ordinary calls flagged / 16 | Evaluable per 16 | Abstentions per 16 | Median seconds from start |
| --- | --- | --- | --- | --- | --- | --- |
| Pulse | 9 | 7 | 9 | 12 | 4 | 88 |
| Pulse and phone motion with angle | 6 | 10 | 6 | 12 | 4 | 88 |
| Both plus receipt within 60 seconds | 4 | 12 | 4 | 8 | 8 | 78.5 |

Every rule missed the proposed target of at least eight changes and zero false offers. Misses include abstentions. The software decides at the final required receipt, with no added simulated processing delay. The script also reports false offers per hour using only 16 minutes of deliberately matched control observations. These counts illustrate ambiguity and cannot estimate everyday error rates. No feature was enabled.

### Round 02 case notes

Read the [combined brief](access/round-02.md) with these corrections. The situations are fictional. These were the initial conditions. See [A5 results](#round-02-verification) below. Count selections from an unlocked phone with Cove open. Count wake, unlock, launch, focus moves, switch scans and braille navigation separately when needed. No setup time or physical gesture count was measured.

**A5 · Moving from Stop to Resume or Start.** Riley pairs a single switch before pottery class, mounts the phone and saves 30 seconds of Centered chimes. When detached, they can select one familiar target. Start takes one selection. Stop takes one while playing. From an ordinary pause the same target means Resume. Both [iPhone](../../ios/Cove/Panel.swift) and [Android](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveSettings.kt) offer Menu → Stop session in two selections, or one with Menu open. Record failure if Riley cannot reach that second target.

Select Stop immediately before Pause or completion and deliver it afterward. Initially, [iPhone](../../ios/Cove/Session.swift) chose the action at activation. The [Android button](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt) captured its app action, but its accessibility node could invoke a newer action. Whether a delayed switch selection changes meaning remains unknown. Require zero unintended starts or resumes and no effect on a replacement session. A deliberate new Start after completion must work once.

**[P5](privacy/round-02.md) · Reading privately.** Alex pairs a braille display and saves 90 seconds of Silent before studying. Compare a detached interval with ordinary reading at the same shared table. [iPhone audio Play](../../ios/Cove/Session.swift) ignores Silent. [Locked Android](../../app/src/main/kotlin/com/example/grounding/app/service/GroundingTileService.kt) asks for unlock. Start → Menu → read → Stop session takes three selections plus navigation.

[Android](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeScreen.kt) shows the cue in Menu. Its [main button](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/CoveLanding.kt) reports mode and duration or a warning. [iPhone](../../ios/Cove/Landing.swift) also exposes the current detail on that button. [Shore](../../ios/Cove/Shore.swift) explicitly requests announcements on step changes with VoiceOver active and the guide off, including Silent. Compare focus held still across seconds 30 and 60 with deliberate reading. Count announcement requests separately from OS speech. Require readable current cues, reachable Stop, zero Cove audio or vibration and no unexpected disclosure in the chosen private setup. Keep assistive settings under user control. Speech, braille and bystander visibility remain unverified.

**[U5](uncertainty/round-02.md) · Returning to Taps.** Sam is deaf and recognizes Cove’s icon but loses track of cues when detached. Save 90 seconds of Taps beforehand. Start once, switch to the parcel code at 22 seconds and reopen Cove at 57, as during ordinary multitasking. [iPhone background](../../ios/Cove/Session.swift) and [Android onStop](../../app/src/main/kotlin/com/example/grounding/app/MainActivity.kt) outside activity recreation [pause Taps](../../engine/intervention/src/main/kotlin/com/example/grounding/engine/intervention/InterventionCoordinator.kt). Reopening alone must leave it paused. Choose Menu → Stop or Resume → Stop, two selections after returning.

With a clock paused at exactly 22 seconds, the next [iPhone](../../ios/Shared/CuePlan.swift) and [Android](../../core/model/src/main/kotlin/com/example/grounding/core/model/CovePlan.kt) cue is due at 22.26 session seconds. Compare uninterrupted playback with immediate Resume at 57 seconds, when that cue falls 57.26 seconds after Start. Require zero background taps, zero catch-up bursts, no sound and no taps after Stop. Felt output and Watch delivery are unverified.

**Scope.** Source only. Xcode’s connection closed when opening the project. The app and device behavior remain untested in this stage.

### Round 02 review

The first run returned three source reviews. After three timeouts, the follow-up collected the missing Apple, Android and cross-device reviews. The six findings below describe the working files before verification. See [the platform sources, counterexamples and verification criteria](review/round-02.md).

* **A5 · Access** (Hole finder). Keep the action attached to Stop during session A and invoke it after an ordinary pause, completion or a deliberate new Start. The [iPhone button](../../ios/Cove/Landing.swift) reads the action again, so it can resume A, start again or stop B. [Android](../../feature/home/src/main/kotlin/com/example/grounding/feature/home/HomeViewModel.kt) sends End even after a pause, but can clear the completed outcome or stop B. Test that Stop, including Menu Stop, ends only the same ongoing exercise across Pause and Resume. A new Start must still work. An input that first reaches the new button is a separate, unverified case.
* **P5 · Privacy** (Hole finder 2). Changing the button value alone leaves [iPhone announcements](../../ios/Cove/Shore.swift) in place. Removing cue text also loses deliberate reading. Compare stationary focus on Stop at 30 and 60 seconds with reading the changing cue in Menu while playing. Count automatic requests separately from accessible text. Pause replaces the cue on both phones. Speech and braille output remain unverified.
* **U5 · Recovery** (Hole finder 3). A last recorded position of 21.975 seconds at backgrounding gives a due time of 57.285 seconds after Resume at 57, not the 57.260 expected with exactly 22 seconds saved. These are calculated times. Test Stop at 57.200 followed by a late poll and require no tap. An uninterrupted 90-second Taps plan has 20 scheduled cues. A missing [Android vibrator](../../engine/haptics/src/main/kotlin/com/example/grounding/engine/haptics/VibratorHapticPlayer.kt) can return silently. A requested tap does not establish felt output.

**Decision** · A5 comes first because a delayed Stop could trigger playback or end someone’s next exercise. No other active task owns the foreground Stop path. Carry the intended action and the identity of the exercise across a pause. Android’s playback attempt ID can change on Resume, and iPhone’s update number changes on Pause. Checking either alone could discard a valid Stop. Keep ordinary Resume and deliberate new Start available.

The [Watch End changes](../../ios/Shared/WristPlayback.swift) and [Android notification tests](../../app/src/androidTest/kotlin/com/example/grounding/app/service/PlaybackLifecycleTest.kt) cover separate controls. The Xcode connection closed on project open and again on the scheme query. This stage used source and documentation only. App behavior under delayed input, switch timing and physical output remain unverified.

### Round 02 verification

**13 Dec 2026 · Complete.** [A5 results and limits](verification/round-02.md) cover the two isolated handoffs and local retest. Coder 3 reproduced the failures. Senior Coder 2 exposed a replayed Resume that restarted both phones. I rejected that version, checked the revision against the same independent cases and fixed a second failure in Android’s accessibility action. A retained Stop now ends the same exercise across pauses. It leaves completed feedback and later exercises intact.

* **Android** · 50/50 independent controls, 176/176 unit tests and 45/45 muted emulator tests passed. Three new interface regressions failed on the original and passed locally. A controlled Settings test passed. Rapid navigation into and out of Settings remains unverified.
* **iPhone** · 39/39 independent controls and 67/67 simulator project tests passed. Five interface checks passed, including a background retry by switching apps after automated Home failed. The connected Xcode destination and build calls timed out. Local Xcode ran the tests.

The counts overlap. Switch dispatch, access to paused Stop with one switch, physical output and cutoff timing remain unverified. P5 and U5 remain open. **Round 03 is due for cases on a later run.** No assignments are active for Round 02.
