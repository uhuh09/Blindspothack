# Round 02 Combined Brief — A5 / P5 / U5

**File:** `docs/scenarios/access/round-02.md`  
**Sources:** `docs/scenarios/improvement.md`, `privacy/round-02.md` (P5), `uncertainty/round-02.md` (U5), `ios/Cove/Session.swift`, `ios/Cove/Landing.swift`, `ios/Cove/MediaControls.swift`, `feature/home/.../CoveLanding.kt`, `feature/home/.../HomeViewModel.kt`, `app/.../GroundingPlaybackService.kt`, `engine/coordinator/.../DefaultInterventionCoordinator.kt`, `engine/haptics/.../VibratorHapticPlayer.kt`

---

## A5 — Pottery class, single switch, mounted phone

**Situation.** Riley takes a community pottery class. Phone is mounted on a tripod at eye level, running a saved 30 s Centered session (chimes only, no voice, no haptics). Riley uses a single adaptive switch (Bluetooth, mapped to Space/Enter) taped to the wheel. During pronounced detachment at 0:18 (step 1, "Notice your hands"), they can fixate on one familiar target — the sun button — but cannot touch the display, speak, or use gestures. They activate the switch to select Stop *just as* the session completes or pauses.

**Ordinary contrast.** Same setup, calm focus. Riley deliberately starts a new 30 s Centered session from the mounted phone, follows chimes, lets it finish. One switch press = Start, no Stop needed (session auto-ends).

**Remaining ability.** Can: fixate on sun button, press single switch (Space/Enter), see large button. Cannot: touch screen, speak, swipe, use two hands (clay), unlock, navigate menus, distinguish pause from end by sight alone.

**Foreground primary control trace (source).**

| Platform | Control | Start path | While playing | After pause | Stop path |
|----------|---------|------------|---------------|-------------|-----------|
| **iOS** | `Landing.swift:65-102` `SessionButton` — `PrimaryAction` = `.start` (home), `.stop` (playing), `.resume` (paused), `.review` (paused+warning). Switch → Space/Enter → `Session.performPrimaryAction()` → `start()` / `home()` / `toggle()` / `present(.menu)`. | `.start` → `Session.start()` → `phase=.playing` | `.stop` → `Session.home()` → `halt()` | `.resume` → `toggle()` → `play(step, resume=true)` | Same button, label flips to "Stop session" |
| **Android** | `CoveLanding.kt:120-212` `SessionButton` — `PrimaryAction` = `START`/`STOP`/`RESUME`/`REVIEW`. Switch → `HomeViewModel.onAction(Start/End)` → `InterventionEvent.ManualStart/Stop`. | `START` → `ManualStart` → coordinator `ManualStart` | `STOP` → `Stop` → coordinator `home()` | `RESUME` → `Resume` → coordinator `Resume` | Same button, contentDescription flips to "Stop" |

**Setup vs. in-the-moment.**
- **Setup (once):** Pair switch → map to Space/Enter → Settings → Accessibility → Switch Control (iOS) / Switch Access (Android) → assign "Tap" to sun button region. Add Lock Screen "Play Cove" (iOS) / Quick Settings tile (Android) as backup. Choose Centered 30s, voice off. **Cost:** ~5 min.
- **In-the-moment:** One switch press. No unlock, no menu, no speech.

**Stale activation risk.** If Riley pressed Start earlier (e.g., 10 min ago), session would have auto-ended (30 s). `Session.hasPublished` guard prevents stale Watch/widget Start from reviving a finished session (`Session.swift:360`). **But:** if session was *paused* (e.g., interruption), a later switch press on `.resume` continues from pause position — label still "Resume session". No visual distinction between "fresh Start" and "Resume from 10 min ago" except position ring.

**Stop while playing vs. after pause.**
- **Playing:** Switch → `.stop` → `home()` → immediate halt, audio stops, button → "Start session".
- **Paused:** Switch → `.resume` → continues. To Stop from pause: must open Menu (swipe) → tap "Stop session" — **requires second action, not reachable by single switch alone**. **Gap:** no direct Stop from paused state on primary button.

**Evidence gaps (unverified).**
- Switch Control / Switch Access timing: focus acquisition, dwell, activation latency — **unverified**.
- Whether switch press on Lock Screen "Play Cove" (iOS) / Quick Settings tile (Android) works identically — **unverified**.
- Visual distinction of pause ring vs. end state at 200% font on mounted phone — **unverified**.

---

## P5 — Shared study table, screen reader + braille, Silent (from privacy/round-02.md)

**Key contradiction flagged.** P5 states instruction text becomes `accessibilityValue`/`stateDescription` during play, leaking prompts via speech unless "speech off + braille only" is manually set. **But** `improvement.md` line 17: "Count actions from the phone's actual starting state, including unlocks." P5 counts from lock but assumes VoiceOver/TalkBack already focused on "Play Cove" — focus acquisition not counted. **Gap:** Lock Screen focus order varies by OS version; "Play Cove" may not be first.

**Falsifiable reproduction (source-only).**
- **Test:** iOS unit — `Session` Silent, playing, step 0 → `primaryAction.rawValue == "Stop session"`, `accessibilityValue` contains "Look around". **Pass:** label/value match. **Fail:** value exposes anchor text ("Notice your hands") early.
- **Control:** Ordinary session — identical labels/values, only internal state differs.

**Measurable pass criterion.** No instruction text in `accessibilityValue`/`stateDescription` before its step. Lock Screen media commands remain generic ("Play"/"Stop") — acceptable.

**Evidence gap.** No physical braille/screen reader output measured. Neighbor audibility of speech **unverified**.

---

## U5 — Deaf person at parcel locker, Taps background ambiguity (from uncertainty/round-02.md)

**Key contradiction flagged.** U5 states "action counts from lock" but both platforms require app foreground for deliberate Resume (tap app icon). P5 counts from lock via Lock Screen controls. **Inconsistency:** U5 assumes Taps has no Lock Screen Resume (no media session), but P5 uses Lock Screen "Play Cove" for Silent. **Source:** `Session.playAudioFromControl()` guards `!silent` — Silent/Taps blocked from Lock Screen Resume. **Correction:** U5 correctly notes Taps has no auto-resume; P5's Lock Screen path only works for audio modes.

**Falsifiable reproduction (source-only).**
- **Test:** Unit test — Taps 90 s, advance to 22 s → `foreground=false` → advance to 57 s → `foreground=true` → advance to 90 s. Count phone haptic requests: expect 0 (22–57 s), 1 at 60 s, 1 at 87.35 s. Verify `halt()` cancels all pending. **Pass:** zero background haptics, Stop clears ticker, no cues after 90 s.
- **Control:** Same test with `foreground=true` throughout — all cues requested.

**Measurable pass criterion.** Zero phone haptic requests during background; Stop clears ticker; no cues after session end.

**Evidence gap.** **No API confirms haptic actuation** (iOS `UIImpactFeedbackGenerator`/`WKHapticType`; Android `Vibrator.vibrate()` fire-and-forget). Felt output, perception, Watch delivery **unsupported**.

---

## Six Reviewers — One Test + Control Per Case

| Case | Hole Finder | Researcher | Test (source-only) | Control |
|------|-------------|------------|-------------------|---------|
| **A5** | Hole Finder 1 | Research 1 | iOS: Switch press on primary button while `.paused` → `Resume` not `Stop`. Simulate `phase=.paused`, `primaryAction=.resume`, dispatch Space → verify `Resume` not `Stop`. **Pass:** `Resume` dispatched. **Fail:** `Stop` dispatched. | Playing → `.stop` → `Stop` dispatched. |
| **A5** | — | — | Android: Switch press on paused primary button → `Resume` not `Stop`. Mock `HomeUiState` paused → `onAction(Start)` → verify `Resume` dispatched. **Pass:** `Resume`. **Fail:** `Stop`. | Playing → `End` → `Stop` dispatched. |
| **P5** | Hole Finder 2 | Research 2 | iOS: Silent playing step 0 → `accessibilityValue` contains step 0 prompt only. **Pass:** no anchor text. **Fail:** anchor text present. | Ordinary Silent — same labels. |
| **P5** | Hole Finder 2 | Research 2 | Android: Silent playing → `SessionButton` `stateDescription` contains "Silent", not instruction text. **Pass:** "Silent" only. **Fail:** prompt text in `stateDescription`. | Ordinary Silent — same. |
| **U5** | Hole Finder 3 | Research 3 | Taps background haptic suppression: advance 22s → bg 35s → fg → verify 0 haptic calls during bg, 1 at 60s, 1 at 87.35s, `halt()` clears. **Pass:** counts match. **Fail:** any bg haptic call. | Foreground throughout — all cues requested. |
| **U5** | — | — | Watch haptic request continuity: mock `WCSession` reachable → background 35s → verify Watch `tick()` still called. **Pass:** Watch cues requested. **Fail:** Watch stops. | `WCSession` unreachable — no Watch cues. |

---

## Combined Handoff (A5/P5/U5) — < 500 words

**A5** exposes the **single-switch Stop gap**: primary button toggles Start/Stop while playing, but *paused* state offers only Resume — no direct Stop. A switch user cannot reach Menu to stop a paused session. Stale pause (minutes old) resumes silently; no visual cue distinguishes fresh Start from Resume. Lock Screen / Quick Settings backup paths **unverified** for switch access. Setup ~5 min, undocumented.

**P5** exposes the **Silent-mode privacy leak via accessibility**: instruction text becomes `accessibilityValue`/`stateDescription` during play. Screen readers speak it unless user manually disables speech + uses braille only. Cove does not enforce, remind, or detect this. Lock Screen media commands use generic labels (safe), but in-app primary button leaks. **Contradiction:** P5 counts actions from lock assuming focus on "Play Cove" — focus acquisition uncounted, order varies by OS.

**U5** exposes the **Taps-mode ambiguity for deaf users**: background suppresses phone haptics (both platforms), no return summary, Watch haptics unconfirmed. Identical phone events for dissociated vs. ordinary multitasking → user cannot distinguish missed cues from session end. **Contradiction:** U5 counts "from lock" but Taps has no Lock Screen Resume (no media session); P5 uses Lock Screen for Silent. Source confirms: `playAudioFromControl()` blocks Silent/Taps.

**Shared root:** All three cases hit **foreground primary control limits** — the approved UI assumes deliberate touch/voice. Switch users lose Stop from pause. Screen reader users leak prompts. Deaf users lose haptic continuity. No mode provides a complete eyes-free, hands-free, speech-free Stop path.

**Unsupported assumptions (flagged):**
- Switch Control/Access timing, focus, activation — **unverified**.
- Lock Screen / Quick Settings switch accessibility — **unverified**.
- Braille display refresh, speech audibility — **unverified**.
- Haptic actuation (phone + Watch) — **unsupported by API**.
- Visual pause vs. end distinction at 200% font — **unverified**.

**Next (for reviewers):** Hole Finders 1/2/3 attempt to break each test. Research 1/2/3 check native Switch Control, Accessibility API, Haptic API for fixes. One Coder prototypes A5 paused-Stop toggle (add `.stop` case for paused `primaryAction`), P5 Silent-mode `accessibilityValue` filter, U5 background haptic summary on return. Senior Coder validates against counterexamples (stale pause, focus order, actuation gaps).

---

*End of Round 02 Combined Brief. Ready for six reviewers.*