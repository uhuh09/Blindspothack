# U5 — Deaf person at a parcel locker switching from Taps to pickup code and back (invented)

**Day sketch.** Sam is deaf, waiting at a busy outdoor parcel locker. They started a saved 90 s Taps session (haptics only) while walking up. At 0:22, a pickup code arrives on screen — they switch to the locker app, enter the code, collect the package (≈35 s), then return to Cove. The phone never locked; Cove stayed in the background. They feel the last haptic at 0:55 but cannot tell if it was the 7th cue, the 8th, or the session end. No sound, no visual cue on the lock screen.

**Paired ordinary interruption.** Same parcel locker, same 35 s app switch, same background duration. Sam is not dissociated — just multitasking. Phone events identical: Cove backgrounded at 0:22, foregrounded at 0:57. Taps cues requested at 0:00, 2.76 s, 5.52 s, 8.28 s, 11.04 s, 30.00 s, 32.76 s, 35.52 s, 38.28 s, 41.04 s, 60.00 s, 62.76 s, 65.52 s, 68.28 s, 71.04 s, 87.35 s (finish).

**Setup (once).** Choose Taps mode, 90 s, haptics on. iOS: confirm `phoneTaps` on (UserDefaults). Android: vibration permission granted. Headphones irrelevant (Taps is silent).

**What Sam can do.** Recognize the Cove app icon, tap it, feel haptics (if delivered), tap the large Stop button. Cannot: hear audio cues, distinguish "missed cue" from "session ended" by feel alone.

**iPhone trace (source).**
- Background at 0:22: `SceneDelegate.sceneDidEnterBackground` → `Session.foreground = false` → `Session.advance()` stops scheduling phone haptics (`ios/Cove/Session.swift:288` requires `foreground && (mode == .taps ...)`). Watch haptics continue via `WCSession` applicationContext (`ios/Cove/WristSession.swift:tick`).
- Return at 0:57: `sceneWillEnterForeground` → `foreground = true` → next `advance()` schedules phone haptics again. **Gap:** cues at 30.00, 32.76, 35.52, 38.28, 41.04 s requested while background → **phone haptics not requested**. Watch haptics requested if Watch reachable.
- Deliberate Resume: tap Cove icon → app foregrounds → no automatic Resume (Taps has no audio). Session continues from current position.
- Immediate Stop: tap Stop button → `HomeAction.End` → `InterventionEvent.Stop` → `Session.home()` → `halt()` → cues cancelled.

**Android trace (source).**
- Background at 0:22: `MainActivity.onPause` → `InterventionCoordinator.dispatch(Pause)` → `DefaultInterventionCoordinator` pauses ticker (`engine/coordinator/.../DefaultInterventionCoordinator.kt:71`). `VibratorHapticPlayer` calls stop.
- Return at 0:57: `onResume` → no automatic Resume (Taps has no media session). `HomeViewModel` restores `HomeUiState` with current position.
- Deliberate Resume: tap Cove icon → app foregrounds → session continues.
- Immediate Stop: tap Stop → `HomeAction.End` → `InterventionEvent.Stop` → coordinator `home()` → `halt()`.

**Action counts (from lock, after setup).**
| Platform | Start (Taps) | Background→foreground | Deliberate Resume | Stop |
|----------|--------------|----------------------|-------------------|------|
| iOS      | 1 tap widget | 1 tap app icon       | 0 (auto-continue) | 1 tap Stop |
| Android  | 1 tap widget | 1 tap app icon       | 0 (auto-continue) | 1 tap Stop |

**App haptic requests vs. felt output (unsupported steps marked).**
| Cue time | iPhone requests phone haptic? | Android requests haptic? | Felt? (unsupported) |
|----------|-------------------------------|--------------------------|---------------------|
| 0:00–0:22 | Yes (foreground) | Yes | Yes |
| 0:30–0:41 | **No (background)** | **No (paused)** | **No — missed** |
| 0:57–1:30 | Yes (foreground) | Yes | Yes |

Watch haptics: requested throughout if `WCSession` reachable (`ios/Cove/WristSession.swift`), but **felt output unverifiable** — no API confirms actuation.

**Timed passing comparison (invented).**
| Scenario | Background 0:22–0:57 | Cues requested in bg | Cues felt in bg | Session end detected? |
|----------|---------------------|---------------------|-----------------|----------------------|
| Parcel locker (dissociated) | 35 s | 5 (30.00–41.04) | 0 | **No — ambiguous** |
| Ordinary multitask | 35 s | 5 (30.00–41.04) | 0 | **No — ambiguous** |

Identical phone events → identical ambiguity. No automatic replay, sound fallback, or later taps after Stop (`Session.halt()` cancels ticker; `ios/Cove/Session.swift:341`, `DefaultInterventionCoordinator.kt:98`).

**Measurable recovery test.** Unit test: `Session` Taps 90 s, advance to 22 s → `foreground = false` → advance to 57 s → `foreground = true` → advance to 90 s. Count phone haptic requests: expect 0 between 22–57 s, 1 at 60 s, 1 at 87.35 s. Verify `halt()` cancels all pending. Pass: zero haptic calls during background; Stop clears ticker; no cues after 90 s.

**Failure hypothesis.** A deaf person relying solely on Taps haptics cannot distinguish "missed cues during background" from "session completed" because: (1) iPhone suppresses phone haptics in background (`Session.swift:288`); (2) Android pauses ticker on `onPause`; (3) no visual/sound summary on return; (4) Watch haptics unconfirmed. The session continues silently, leaving the user uncertain.

**Source evidence limit.** Source shows *request* logic only (`Session.advance()`, `VibratorHapticPlayer.tap()`, `WristSession.tick()`). **No API confirms haptic actuation** (iOS `UIImpactFeedbackGenerator`/`WKHapticType` fire-and-forget; Android `Vibrator.vibrate()` asynchronous). Felt output, perception gaps, and Watch delivery remain unverified. `ios/Cove/Session.swift:288`, `engine/haptics/.../VibratorHapticPlayer.kt:14`, `ios/Cove/WristSession.swift:92`, `engine/coordinator/.../DefaultInterventionCoordinator.kt:71`.

---
Handoff to USEAGENT 1: file `docs/scenarios/uncertainty/round-02.md`. Failure hypothesis: Taps mode background suppression + no return summary + unconfirmed Watch haptics = deaf user cannot distinguish missed cues from session end. Specific limit: source traces haptic *requests* only; actuation and perception are unsupported steps. Measurable test: unit test verifying zero phone haptic requests during background, Stop clears ticker, no cues after session end.