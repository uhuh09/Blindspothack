# Access Cases — A1–A3

Frozen before scoring on December 13, 2026. Each case traces the existing Cove app (iOS `Cove.xcodeproj`, Android `:app`) and docs (`README.md`, `mobile-checks.md`, `signal-replay.md`, `protocol.md`) for a fictional situation. No devices, builds, real people, private data, extra edits, recording, commits, or delegation.

---

## A1 — Phone out of reach, unable to tap

**Situation.** A person is sitting on a couch experiencing a DPDR wave. The phone is on a side table 2 m away. They cannot stand or reach it. They wear a paired Apple Watch (watchOS 10+). The Watch shows the Cove face with a large Start button.

**Goal.** Start a saved 90-second Spatial session from the Watch without touching the phone. Hear chimes through confirmed Bluetooth headphones. Stop immediately from the Watch if needed.

**Remaining capability.**
- Can raise wrist, tap Watch screen, speak.
- Cannot reach phone, cannot unlock phone, cannot tap phone screen.
- Voice intact enough to confirm headphone route if prompted (but Watch Start should not require it).

**Device readings & limits.**
- Watch: `WCSession` reachable (`isReachable == true`), `WKExtendedRuntimeSession` active, `WristSession.online == true`.
- Phone: locked, screen off, `WCSession` activated, `Bridge.availability == true`.
- Headphones: paired, `AVAudioSession.routeDescription.outputs` contains Bluetooth HFP/A2DP, `Sound.canSpeak == true` after prior confirmation.
- Watch Start path: `WristSession.command(.start)` → `Bridge.ask(.start, ...)` → `Session.handle(.start, ...)` on phone → `Session.start()` → `Session.publish(.playing, ...)` → `Bridge.send(snapshot)` → Watch `accept(snapshot)` → `WristSession.running == true` → `WKInterfaceDevice.play(.click)` on each cue.
- Lead times: `Snapshot.lead = 0.60s` (unpaired), `pairedLead = 1.60s` (paired, foreground), `wakeLead = 2.60s` (paired, background). Phone is background → `wakeLead` applies.
- Watch taps: `WKHapticType.click` at each chime cue (max 1 per poll, `CueCursor.maxLate = 0.15s`).
- Phone audio: `Media3GroundingPlayer` via `GroundingPlaybackService` (foreground `mediaPlayback`), scheduled with `lead = wakeLead`.
- Stop path: Watch `command(.stop)` → `Bridge.ask(.stop, ...)` → `Session.handle(.stop, ...)` → `Session.home()` → `Session.halt()` → `publish(.idle)` → Watch `accept(.idle)` → `WristSession.inSession == false`.
- **Gap:** `BeginCove` (widget/Shortcuts) requires `authenticationPolicy = .requiresLocalDeviceAuthentication`. Watch `command(.start)` bypasses this via `WCSession` interactive message, but `Session.handle(.start, ...)` has guard `guard !hasPublished || revision == snapshot.revision` and `if !options.mode.muted || foreground { watchReady = true; start() }`. If phone is cold (never launched this boot), `hasPublished == false` → Start proceeds. If phone has run before, `hasPublished == true` and `revision` must match. Watch sends `revision: lastRemote` (last known phone revision). If phone revised since (e.g., background route change), Start is rejected → Watch shows `"Check iPhone"`.

**Start → cues → immediate Stop (happy path).**
1. Raise wrist → Cove face visible.
2. Tap large "Start both" button (`WristSession.command(.start)`).
3. Phone wakes (background), schedules audio with `wakeLead = 2.60s`, publishes `.playing`.
4. Watch receives snapshot, `running == true`, shows progress ring, plays click at each chime.
5. Chimes play through confirmed Bluetooth headphones (spatial, per `CuePlan.spatial = true`).
6. At any time, tap "End" on Watch → `command(.stop)` → phone `home()` → audio stops, Watch shows "Take your time."

**Failure modes.**
| # | Trigger | Symptom | Root cause (code) |
|---|---------|---------|-------------------|
| F1 | Phone cold-launched this boot, Watch Start sent | Watch shows "Starting…" then "Check iPhone" | `Session.handle(.start)` guard `!hasPublished || revision == snapshot.revision` — cold launch has `hasPublished == false` so passes, but `Bridge.ask` times out after 8s (`WristSession.command` line 132–135) if phone process not yet ready to respond. |
| F2 | Phone has run before, background route change occurred (e.g., headphones disconnected/reconnected) | Watch Start rejected, alert "Check iPhone" | `revision` mismatch: phone `snapshot.revision` incremented on `outputChanged()`, Watch `lastRemote` stale. |
| F3 | Headphones not confirmed for voice (`Sound.canSpeak == false`) but mode = Spatial | Chimes play, voice guidance silent (expected), but Watch shows no warning | Not a failure — voice is opt-in, Spatial chimes work without voice. |
| F4 | Watch `isReachable == false` (phone out of Bluetooth range, or Watch Wi-Fi only, phone asleep) | Start button disabled (`wrist.busy` or `!wrist.online`), "Phone offline" | `Bridge.ask` returns `completion(nil)` immediately (line 35–37), 8s timeout fires `done(nil)` → `alert = "Check iPhone"`. |
| F5 | Watch `WKExtendedRuntimeSession` expires or invalidated during session | Taps stop, progress ring freezes, session continues on phone | `WristRuntime.extendedRuntimeSessionDidInvalidate` → `session = nil`, but `WristSession.tick()` only checks `Task.isCancelled`. No auto-reconnect logic. |
| F6 | Phone `GroundingPlaybackService` killed by OS (memory pressure) | Audio stops, Watch still shows running, Stop from Watch fails | `Session.halt()` cancels ticker, but if process dies, `Bridge.respond` never called → Watch timeout → "Check audio on iPhone". |

**Reproducible steps (simulated, no hardware).**
1. Simulator: iPhone 18 Pro + Apple Watch Series 10 (paired).
2. Cold launch: kill phone app, ensure Watch app not running. Tap Watch Start. Observe 8s timeout or success.
3. Warm launch: launch phone app once, background it. Change Bluetooth route (simulate `AVAudioSessionRouteChangeNotification` with `oldDeviceUnavailable`). Tap Watch Start. Observe revision mismatch rejection.
4. Reachability: disable `WCSession` reachability (mock `link.isReachable = false`). Tap Watch Start. Observe immediate `completion(nil)` → alert.
5. Stop race: start session, immediately tap Watch Stop. Verify phone `home()` called, audio stops, Watch shows idle.

**Measurable pass condition.**
- Cold launch: Watch Start → phone audio playing within 5s (covers `wakeLead 2.60s` + scheduling + BT latency), Watch `running == true` within 3s.
- Warm launch with route change: Watch Start rejected cleanly (alert "Check iPhone"), no partial audio start.
- Stop: Watch Stop → phone audio stopped within 1s, Watch `inSession == false` within 2s.
- All measured via `Trace.note` timestamps in simulator (`DEBUG && targetEnvironment(simulator)`).

**Assumptions.**
- Watch and phone paired, `WCSession` activated, Watch app installed.
- Bluetooth headphones previously confirmed for voice (or mode is Silent/Taps/Centered without voice).
- Phone not in Low Power Mode (would throttle background execution).
- `GroundingPlaybackService` allowed `foregroundServiceType = mediaPlayback`.
- No concurrent Cove session on phone.

**Research question (for Research 1).**
> **Evidence:** What is the measured cold-launch latency from Watch `command(.start)` to phone `Session.publish(.playing)` on physical devices (iPhone 15/16, Watch Series 9/10), including `WCSession` activation, process launch, `GroundingPlaybackService` start, and Bluetooth audio route acquisition? **Smallest change:** Add a `Trace.note("watch-cold-start", timestamp)` at `WristSession.command(.start)` entry and `Session.publish(.playing)` exit, then run 20 physical cold launches. **Test:** Pass if median latency ≤ 4s (allowing 2.6s `wakeLead` + 1.4s margin). Fail if > 6s or any timeout.

**Checkpoint — A1.**
- **Findings:** Watch Start bypasses phone authentication via `WCSession` interactive message. Cold launch works if phone process starts within 8s timeout. Warm launch fails on revision mismatch after route change. Stop is immediate on Watch (local `endHere()`) but phone acknowledgement can race.
- **Open questions:** (1) Cold-launch latency distribution on hardware. (2) Whether `WKExtendedRuntimeSession` reliably survives 180s session. (3) Whether `wakeLead = 2.60s` is sufficient for Bluetooth route acquisition on all iOS versions.
- **Exact next action:** Research 1 to measure cold-launch latency on hardware (20 runs). Hole finder to challenge Watch-only Stop race when phone unreachable.
- **Marked for:** Research 1 (cold-launch latency), Hole finder (Watch Stop race, revision mismatch).

---

## A2 — Conversing while detached

**Situation.** A person is in a low-stakes conversation (e.g., ordering coffee, brief checkout chat) when a DPDR wave hits. They feel detached, surroundings look flat, but speech and hearing are intact. Phone is in pocket. They can speak to Siri ("Hey Siri, start Cove") or raise wrist to Watch. They need to start a session without breaking the conversation or pulling out the phone.

**Goal.** Start a saved 30-second Centered session via voice (Siri) or Watch, hear chimes through AirPods (already in ears, confirmed), complete the exercise while continuing to speak/listen if needed, stop from Watch or Siri.

**Remaining capability.**
- Full speech, hearing, language.
- Can raise wrist, say "Hey Siri", tap Watch.
- Cannot safely pull phone from pocket, unlock, tap screen.
- Attention divided: conversation continues, but grounding cues are brief (chimes + 3 prompts over 30s).

**Device readings & limits.**
- Siri path: `BeginCove` AppIntent (`authenticationPolicy = .requiresLocalDeviceAuthentication`). On iOS 17+, Siri can run intents from Lock Screen if "Allow Siri When Locked" enabled. Intent runs → `CoveStartAction.run()` → `Session.start()`.
- Watch path: same as A1.
- Audio route: AirPods in ears → `AVAudioSession.routeDescription.outputs` contains Bluetooth A2DP, `Sound.canSpeak == true` (previously confirmed).
- Mode: Centered (mono chimes, no spatial processing), 30s duration → `stepLength = 10s`. Cues at ~0s (chimes), 10s (anchor), 20s (room).
- Voice guidance: if `voice == true` and `Sound.canSpeak`, `Session.advance()` calls `sound.say("chime")`, `sound.say(anchor)`, `sound.say("room")` at cue times. This plays *over* conversation.
- **Gap:** `BeginCove` requires authentication. If phone locked and "Allow Siri When Locked" off, Siri fails. Watch Start works if reachable (A1). No "background-only" intent for Siri that skips auth.
- **Gap:** `PlayCoveAudio` (Lock Screen/Control Center control) has `authenticationPolicy = .alwaysAllowed` and `openAppWhenRun = false`, but it only *resumes* or *starts audio* — it cannot start a new session from `.home` or `.complete` (see `Session.playAudioFromControl()`: `guard !silent, primaryAction == .start || primaryAction == .resume`). If phase == `.home`, it does nothing.
- **Gap:** Conversation audio ducking: iOS does not automatically duck media for Siri/voice. Chimes + voice guidance play at `options.volume` (default 0.38) mixed with conversation. No adaptive gain.

**Start → cues → immediate Stop (happy path, Watch).**
1. Raise wrist → tap "Start both" → session starts (A1 path).
2. Chimes play (Centered, mono) through AirPods at 10s intervals.
3. At 10s: anchor prompt (e.g., "Notice your hands.") — if voice on, spoken; else text on Watch/phone.
4. At 20s: "Listen to the room." prompt.
5. At 30s: finish chime → session ends, Watch shows "Take your time."
6. Stop anytime: tap "End" on Watch.

**Start → cues → immediate Stop (happy path, Siri).**
1. "Hey Siri, start Cove" → `BeginCove.perform()` → authentication (Face ID/Touch ID/passcode if locked) → `Session.start()`.
30s Centered session plays through AirPods.

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Phone locked, "Allow Siri When Locked" off | Siri: "You'll need to unlock your iPhone first." | `BeginCove.authenticationPolicy = .requiresLocalDeviceAuthentication`. |
| F2 | Siri intent runs, but `CoveStartAction` default throws `CocoaError(.featureUnsupported)` | Siri: "Cove isn't set up for this." | App not launched this boot → `AppDependency` default used (BeginCove.swift line 26). |
| F3 | Voice guidance plays over conversation, person misses anchor prompt | Chimes + spoken cues overlap speech | No ducking, no pause-on-speech detection. `Session.advance()` calls `sound.say()` unconditionally if `voice && !silent`. |
| F4 | AirPods removed mid-session (route change) | `outputChanged()` → `pause("Audio output changed...")` → session pauses, voice revoked | `Session.outputChanged()` line 388–401. |
| F5 | Watch unreachable (phone in pocket, body blocking BT) | Watch Start fails → "Check iPhone" | `Bridge.ask` requires `link.isReachable`. |
| F6 | Lock Screen `PlayCoveAudio` tapped while phase == `.home` | Nothing happens (button appears active but no audio) | `Session.playAudioFromControl()` guards `primaryAction == .start || .resume` but returns early if `silent` or wrong phase. |

**Reproducible steps (simulated).**
1. Siri locked: simulator + `xcrun simctl spawn booted` mock Siri intent with locked device, `authenticationPolicy` check.
2. Cold Siri: kill app, trigger `BeginCove` via AppIntents test harness. Verify `CoveStartAction` default throws → intent fails.
3. Voice overlap: simulate `Session.advance()` with `voice == true`, `sound.say()` calls, measure audio overlap with synthetic speech track.
4. Lock Screen control: `MediaControls` update with `active = false`, `playing = false`, `canResume = false` → `PlayCoveAudio` performs no-op.

**Measurable pass condition.**
- Siri cold start: intent succeeds (no `.featureUnsupported`) within 3s of invocation on warm device.
- Watch start: same as A1 pass condition.
- Voice overlap: if `voice == true`, spoken cues do not overlap user speech > 50% of cue duration (requires speech activity detection — not implemented).
- Lock Screen control: when phase == `.home`, `PlayCoveAudio` starts session (change `playAudioFromControl()` to allow `.home` → `start()`).

**Assumptions.**
- AirPods confirmed for voice previously.
- "Allow Siri When Locked" enabled for Siri path.
- Watch reachable (on wrist, phone in pocket but not shielded).
- Conversation at normal volume (~60 dB), chimes at 0.38 gain.

**Research question (for Research 1).**
> **Evidence:** Does iOS 17+ `AudioPlaybackIntent` (`PlayCoveAudio`) support starting a *new* session from `.home` when `authenticationPolicy = .alwaysAllowed`? Current code blocks this. **Smallest change:** Modify `Session.playAudioFromControl()` to call `start()` when `primaryAction == .start` and `!silent`, keeping `openAppWhenRun = false`. **Test:** Lock Screen "Play Cove" button starts 30s Centered session from cold `.home` without unlocking, audio plays through confirmed headphones, Stop from Lock Screen (via `MediaControls` stop command) ends session. Verify on simulator + 5 physical devices.

**Checkpoint — A2.**
- **Findings:** Siri path blocked by auth; cold Siri fails due to `AppDependency` default. Watch path same as A1. Lock Screen `PlayCoveAudio` cannot start new session — only resumes. Voice guidance has no conversation-awareness.
- **Open questions:** (1) Can `PlayCoveAudio` be extended to start new sessions? (2) Does Apple allow `AudioPlaybackIntent` to transition from `.idle` to `.playing`? (3) Speech overlap — is it a real problem or acceptable?
- **Exact next action:** Research 1 to verify `AudioPlaybackIntent` capabilities and test modified `playAudioFromControl()`. Hole finder to challenge conversation overlap.
- **Marked for:** Research 1 (Lock Screen start), Hole finder (voice overlap).

---

## A3 — Non-obvious accessibility barrier: "Silent mode + large text + foldable = clipped Stop button"

**Situation.** A person with low vision uses Android at 200% font scale on a foldable phone (e.g., Pixel Fold) in half-folded tabletop mode (horizontal crease). They run a 30-second Silent session (text prompts only). The session starts, but the Stop button (square icon) is clipped by the fold/hinge area, making it untappable. They cannot stop the session without unfolding the phone or using the notification tile.

**Goal.** Start and stop a Silent session on a folded Android device at 200% font scale without the Stop button being obscured by the folding feature.

**Remaining capability.**
- Can see large text, tap screen.
- Cannot easily unfold phone (one hand occupied, or physical difficulty).
- Can use Quick Settings tile (if reachable) or notification to stop.

**Device readings & limits.**
- Android: `WindowLayoutInfo` reports `FoldingFeature` with `bounds` covering hinge, `state = HALF_OPENED`, `orientation = HORIZONTAL`.
- `CoveLayout.landingPane()` (feature:home) computes pane bounds avoiding folds.
- `CoveLanding` → `SessionButton` diameter = `minOf(maxWidth * .56, maxHeight * .43, maxWidth * .46.coerceIn(132..224))`, `coerceAtLeast(48)`.
- At 200% font scale, `LocalDensity.fontScale = 2.0`, `diameter` shrinks to `coerceAtLeast(48.dp)`.
- `SessionButton` centered via `Modifier.align(Alignment.Center).padding(top = (108.dp + diameter - maxHeight).coerceAtLeast(0.dp))`.
- **Gap:** `CoveLayout` avoids placing the landing pane *over* a fold, but `SessionButton` is centered *within* the pane. If pane is split by a horizontal fold (tabletop), the button may straddle the fold or fall in the lower pane where touch is unreliable.
- **Gap:** `mobile-checks.md` line 54: "The layout can only avoid hinges it knows about." AndroidX `WindowManager` may not report all hinge geometries.
- **Gap:** Silent mode has no audio/haptic feedback — only visual Stop button. No `VibratorHapticPlayer` tap (mode is `.silent`, not `.taps`).
- **Gap:** Quick Settings tile (`GroundingTileService`) shows active state and can stop, but requires pulling down shade — two-handed on folded device.

**Start → cues → immediate Stop (happy path).**
1. Tap "Start Cove" 2×2 widget → `HomeViewModel.onAction(Tile)` → `InterventionEvent.ManualStart` → session starts.
2. Screen shows text prompts at 0s, 10s, 20s (via `Prompt` composable).
3. Primary button shows square Stop icon (`PrimaryAction.STOP`).
4. Tap Stop → `HomeAction.End` → `InterventionEvent.Stop` → session ends.

**Failure mode.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Foldable half-open horizontal, 200% font, Silent mode | Stop button center falls in hinge bounds → touch not registered, or button visually split | `CoveLayout` places pane to avoid fold, but `SessionButton` centered in pane may still overlap fold if pane spans it. `CoveLanding` does not query `FoldingFeature` bounds for button placement. |
| F2 | Quick Settings tile used to stop | Works, but requires two-handed shade pull on folded device | Not a code failure — accessibility gap. |
| F3 | Notification media controls | Available, but small targets at 200% font | System UI, not app-controlled. |

**Reproducible steps (simulated).**
1. Android Studio preview: `CovePreviews.kt` with `folds = listOf(FoldingFeature(bounds = Rect(0, 500, 1800, 540), ...))` (horizontal crease at mid-height), `fontScale = 2.0f`.
2. Render `HomeScreen` with `state.active != null`, `phase = .playing`, `mode = SILENT`.
3. Measure `SessionButton` center Y vs fold bounds. If `centerY in fold.bounds.top..fold.bounds.bottom` → FAIL.
4. Repeat with vertical fold (book mode), tabletop (horizontal, top half), and no fold.

**Measurable pass condition.**
- For all `WindowLayoutInfo` configurations in `CovePreviews.kt` (including synthetic dual-hinge, tabletop, book), at font scales 1.0–2.0:
  - `SessionButton` bounds do not intersect any `FoldingFeature.bounds`.
  - `SessionButton` diameter ≥ 48dp (touch target).
  - Quick Settings tile shows correct active state and Stop works.

**Assumptions.**
- AndroidX `WindowManager` reports folds accurately.
- User runs Silent mode (no audio/haptic fallback for Stop).
- Foldable device runs API 30+ with `androidx.window:window:1.3.0`.

**Research question (for Research 1).**
> **Evidence:** On physical foldables (Pixel Fold, Galaxy Z Fold 6), does `WindowLayoutInfo` reliably report horizontal crease bounds in half-folded tabletop mode? **Smallest change:** Add `FoldingFeature` bounds check in `CoveLayout.landingPane()` to shift pane *and* button away from fold, or split button into two halves (one per pane) with synchronized state. **Test:** Deploy debug APK to 3 foldables, run 10 Silent sessions each at 200% font in tabletop mode. Pass if 0/30 sessions have Stop button intersecting fold.

**Checkpoint — A3.**
- **Findings:** Layout avoids folds for *pane* but not for *button within pane*. Silent mode has no non-visual Stop. Quick Settings tile is fallback but harder on folded device. `mobile-checks.md` acknowledges "layout can only avoid hinges it knows about."
- **Open questions:** (1) Real foldable `WindowLayoutInfo` fidelity. (2) Whether dual-pane button (synced) is feasible in Compose. (3) Whether haptic tap on Stop press (even in Silent) helps.
- **Exact next action:** Research 1 to test foldable `WindowLayoutInfo` on hardware. Hole finder to challenge Silent-mode Stop accessibility.
- **Marked for:** Research 1 (foldable layout fidelity), Hole finder (Silent Stop accessibility).

---

## Handoff — Highest impact gap and test

**Highest impact gap:** **A1 cold-launch Watch Start latency and reliability.** This is the only path for "phone out of reach" — a core access promise. Failure means the person cannot start grounding at all. Affects both platforms (Watch + phone). The 8s timeout is a hard cliff.

**Recommended test:** Research 1 to run 20 physical cold launches (iPhone 15/16 + Watch Series 9/10), measure `WCSession` activation → `Session.publish(.playing)` latency. Pass if median ≤ 4s, 0/20 timeouts. If fail, smallest fix: increase `WristSession.command` timeout from 8s to 15s, add `WKExtendedRuntimeSession` keep-alive during start handshake, and trace each stage.

**Secondary gap:** **A3 Silent-mode Stop on foldables.** Affects growing device class. Test on 3 foldables at 200% font.

**Tertiary gap:** **A2 Lock Screen `PlayCoveAudio` cannot start new session.** Quick fix: modify `Session.playAudioFromControl()` to allow `.home` → `start()`. Test on 5 devices.

---

*End of A1–A3. Checkpoints saved. Ready for Research 1 and Hole finder pickup.*