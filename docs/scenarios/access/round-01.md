# Round 01 Combined Brief — A4 / P4 / U4

**File:** `docs/scenarios/access/round-01.md`  
**Sources:** `docs/scenarios/improvement.md`, `privacy/round-01.md` (P4), `uncertainty/round-01.md` (U4), `ios/Cove/Session.swift`, `app/.../PlaybackControls.kt`, `engine/safety/.../SafetyGate.kt`, `feature/home/.../HomeViewModel.kt`

---

## A4 — Night-shift commuter, low vision, one hand, no speech

**Situation.** Jamie works 11 PM–7 AM warehouse shifts. Commutes standing on a packed bus, phone in jacket pocket, one hand on a pole. Low vision (200% font, VoiceOver off). Derealization hits at 05:30 — world flattens, speech drops out, but touch and hearing remain. Saved: 30 s Centered, Silent mode (no chimes), no voice, haptics on.

**Ordinary contrast.** Same bus, same grip, same phone. Jamie *chooses* a 30 s Silent session to reset focus before shift end. Deliberate, controlled, stops when the bus lurches.

**Remaining ability.** Can: feel phone shape, tap screen through pocket fabric (capacitive), press side button, hear haptic taps. Cannot: see screen, speak, use both hands, unlock, navigate menus, distinguish Silent from Taps by feel.

**Locked Play → Stop (iOS).**  
1. Press side button → Lock Screen → "Play Cove" control lit → press/hold 1.5 s → haptic taps start (step 0: "Notice each tap", step 1: "Feel your hands", step 2: "Listen to the room").  
2. Press/hold same control → Stop → haptics cease, session ends.

**Locked Play → Stop (Android).**  
1. Swipe down (locked) → "Start Cove" tile → media card shows Pause/Stop → tap Stop.

**First-use setup cost.**  
- iOS: Add Lock Screen "Play Cove" control (Settings → Control Center → +). Enable "Allow Siri When Locked" for voice fallback (not used here). Confirm haptics work in Settings → Accessibility → Touch.  
- Android: Add 2×2 "Start Cove" widget to Home Screen (long-press → Widgets). Grant "Display over apps" for tile (auto). Test haptics in Settings → Vibration.  
**Cost:** ~3 min per platform, one-time. No clinician needed.

**Repeated / missed tap friction.**  
- Pocket fabric may register double-tap → `HomeViewModel.onAction(Tile)` dispatches `ManualStart` twice. Coordinator deduplicates via `hasPublished` guard, but second tap within 40 ms can race.  
- Missed tap (fabric too thick) → no session, no feedback. No haptic confirmation that Start was received.

**Evidence gaps.**  
- No capacitive-through-fabric test data.  
- Silent mode Stop = visual only (square icon). No haptic on Stop press.  
- Lock Screen "Play Cove" on iOS: `playAudioFromControl()` starts session but **does not toggle Stop** — second press restarts, not stops. **Correction from improvement.md line 33:** "Pressing Play again while playing does not request Stop. Verify the actual Stop path separately."

---

## P4 — Shared housing, one earbud, no private room (from privacy/round-01.md)

**Key correction.** P4 states: "if she had tapped Stop first (phase `.home`), `primaryAction == .start` → `playAudioFromControl()` calls `start()` → `sound.prepare()` does not check `eligible` → Spatial chimes play through speaker." **Confirmed.** `Session.playAudioFromControl()` (ios/Cove/Session.swift:211-216) lacks `guard sound.eligible else { return }`. Android blocks via `SafetyGate.outputAllowed()` on Resume.

**Combined test for Hole Finder 1 / Research 1.**  
- **Test:** iOS unit test. Mock `AVAudioSession` → built-in speaker after route loss. Start 90s Spatial (paused) → Stop (phase `.home`) → Lock Screen "Play Cove" intent. **Pass:** `sound.prepare()` throws/nil, zero `track?.play()` calls. **Fail:** any chime scheduled.  
- **Control:** Same test with confirmed earbud route → chimes play (deliberate start allowed).  
- **Smallest fix:** Add `guard sound.eligible else { return }` at `playAudioFromControl()` entry.

---

## U4 — Fluctuating derealization during video call (from uncertainty/round-01.md)

**Paired examples.** Derealization call (09:45–10:00) vs. ordinary call (10:00). Identical readings: Watch HR 78→84 bpm, phone motion 0.06–0.08, upright 70°, screen off. Watch→phone receipt 40–90 s batch delay.

**Three checks that mislead in both.**  
1. Pulse rise ≥ 8 bpm ×2 windows → passes both.  
2. Phone motion ≤ 0.12 + upright → passes both.  
3. Watch receipt ≤ 60 s → fails both (batch delay), but late batch retroactively confirms phantom change.

**Falsifier (seed 61001).** Three windows 09:50–09:51 identical → offer at 09:52:30 for both. Late Watch variant: off-wrist 09:48–09:55 → delayed offer at 09:56:30 during ordinary call.

**Combined test for Hole Finder 3 / Research 3.**  
- **Test:** Freeze rule: (HR rise ≥8 bpm ×2) ∧ (motion ≤0.12 ∧ upright) ∧ (receipt ≤60 s). Score 16 paired synthetic seeds. **Pass:** false offers = 0/24h on ordinary; target offers ≥50% on derealization; misses counted. **Fail:** any false offer. Current: 24/24 matched pairs false (signal-replay.md).  
- **Control:** Same rule on seeds with clear motion/angle difference → offers only on target.  
- **Smallest change:** Require receipt ≤30 s AND add a fourth check (e.g., screen-on duration) to break symmetry.

---

## Six Reviewers — One Test + Control Per Case

| Case | Hole Finder | Researcher | Test (reproducible, source-only) | Control |
|------|-------------|------------|----------------------------------|---------|
| **A4** | Hole Finder 1 | Research 1 | iOS: Pocket double-tap race → `ManualStart` deduplication. Simulate two `Tile` events 20 ms apart. **Pass:** one session, no crash. **Fail:** two sessions or exception. | Single tap → one session. |
| **A4** | — | — | Android: Fabric missed tap → no haptic ack. Mock `Vibrator.hasVibrator()=true`, no tap callback. **Pass:** UI shows no session, no error. | Direct tap → session starts, haptic fires. |
| **P4** | Hole Finder 1 | Research 1 | iOS: Stop → Lock Screen Play leak (above). **Pass:** zero chimes on speaker. **Fail:** any chime. | Earbud confirmed → chimes play. |
| **P4** | Hole Finder 2 | Research 2 | Android: Widget Resume after route change. Mock `AudioConnectionTracker=SPEAKER`, paused Spatial. Tap widget → `HomeAction.Tile` → `Resume`. **Pass:** `SafetyGate` blocks, session stays paused. **Fail:** audio starts. | Original earbud route → Resume plays. |
| **U4** | Hole Finder 3 | Research 3 | Combined rule on 16 paired seeds (above). **Pass:** 0 false offers, ≥50% target, misses tracked. **Fail:** any false offer. | Seeds with motion spike → 0 offers on both. |
| **U4** | — | — | Late Watch batch variant. Watch off-wrist 09:48–09:55, returns 09:56. **Pass:** no offer during ordinary call at 09:56:30. **Fail:** offer fires. | Watch present → offer only on target call. |

---

## Highest-Impact Test (for immediate pickup)

**A4 iOS Lock Screen Stop toggle** — `playAudioFromControl()` does not toggle Stop (improvement.md line 33).  
**Test:** Lock Screen "Play Cove" pressed while `phase == .playing` → should dispatch `Stop`, not `Start`.  
**Source:** `Session.playAudioFromControl()` (ios/Cove/Session.swift:211-216) only checks `primaryAction == .start || .resume`. When playing, `primaryAction == .stop`.  
**Fix:** Add `if primaryAction == .stop { coordinator.dispatch(InterventionEvent.Stop); return }` before `start()` call.  
**Pass condition:** Simulator + AppIntents harness: press Play Cove while session active → `Stop` dispatched, audio halts, control updates to Start. No second session created.

---

## Linked Handoff (A4/P4/U4) — < 450 words

**A4** exposes the "one hand, no speech, low vision" gap: Lock Screen Play works but Stop doesn't toggle; Silent mode has no haptic Stop confirmation; pocket fabric causes missed/double taps. First-use setup is ~3 min but undocumented.

**P4** exposes the privacy leak: iOS Lock Screen Play starts Spatial chimes on speaker after Stop (phase `.home`) because `playAudioFromControl()` skips `sound.eligible` check. Android blocks correctly via `SafetyGate` re-check on Resume. **Correction:** P4's "fresh speaker chimes vs paused Resume" confusion — the leak is *fresh start after Stop*, not Resume.

**U4** exposes the detection symmetry: three plausible checks (HR rise, low motion+upright, Watch receipt) all pass on *identical* readings for derealization and ordinary calls. Late/absent Watch batches create phantom offers. Current rule: 24/24 matched pairs false.

**Shared root:** All three cases converge on **locked/remote entry points** (Lock Screen, Quick Settings, Watch, widget) where the person cannot verify output, confirm intent, or recover from a mis-tap. The approved UI assumes deliberate, visible interaction — these cases break that assumption.

**Next:** Research 1/2/3 test the six reproducers above. Hole Finders 1/2/3 attempt to break each. One Coder implements the A4 Stop toggle fix (2 lines) and P4 `sound.eligible` guard (1 line). Senior Coder validates against counterexamples (double-tap, route flip, late batch). Orchestrator integrates only verified fixes.

---

*End of Round 01 Combined Brief. Ready for six reviewers.*