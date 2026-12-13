# Privacy & Cue Cases — P1–P3

Frozen before scoring on December 13, 2026. Each case traces the existing Cove app (iOS `Cove.xcodeproj`, Android `:app`) and docs (`README.md`, `mobile-checks.md`, `signal-replay.md`, `protocol.md`, `safety-and-privacy.md`) for a fictional situation. No devices, builds, real people, private data, new clinical content, extra edits, commits, or delegation.

---

## P1 — Private cue leaks after headphone change

**Situation.** A person is in a shared open-plan office wearing confirmed Bluetooth headphones, running a 90-second Spatial session with voice guidance (anchor = "feet"). Mid-session (at ~45s, during the SENSORY_GROUNDING phase), their headphones lose connection (battery dies). The phone's SafetyGate revokes voice consent and pauses with "Audio output changed. Check your headphones before continuing." The person, distracted, taps Resume on the Lock Screen (`PlayCoveAudio`) without noticing the phone has fallen back to the built-in speaker. The Spatial chimes (now mono) and the next voice prompt ("Notice the surface supporting your feet.") play audibly to nearby colleagues. The person hears it from the speaker, realizes the leak, and taps Stop immediately.

**Goal.** Ensure that when a private headphone route is lost mid-session, no spoken content or Spatial chimes ever play through a non-private route (speaker, car audio, unverified Bluetooth), even if the user taps Resume on the Lock Screen or Watch.

**Remaining capability.**
- Can hear the leaked audio, recognize it as a privacy breach, tap Stop on phone/Lock Screen/Watch.
- Cannot prevent the Resume tap once the route has changed; the UI shows Resume as available.
- Voice consent is revoked in memory (`Sound.canSpeak == false` on iOS, `voiceConnection` mismatch on Android), but the Lock Screen Resume path does not re-check the route before playing.

**Device readings & limits.**
- iOS: `Session.outputChanged()` fires on `AVAudioSession.routeChangeNotification` with `oldDeviceUnavailable`. It calls `sound.revoke()` (clears `consentedOutput`), sets `voice = false`, and `pause(warning)`. `session.currentRoute.outputs` now contains `.builtInSpeaker`. `Sound.eligible == false` (rule #14: only one output, must be headphones/Bluetooth A2DP/LE/HFP). `Sound.canSpeak == false`.
- Android: `AndroidAudioRouteMonitor` receives `ACTION_AUDIO_BECOMING_NOISY` or device removal callback. `AudioConnectionTracker` updates to `SHARED_OR_UNKNOWN` or `BUILT_IN_SPEAKER`. `Media3GroundingPlayer.outputAllowed()` returns `false` for voice (line 52: `plan.voiceConnection != output.privateRevision`) and `false` for chimes on speaker unless `manualChimes && VOICE_FREE && !AUTOMATIC_OFFER` (SafetyGate line 143–147). The coordinator receives `RouteLost` → pauses with message.
- **Gap (iOS):** `Session.playAudioFromControl()` (line 211–216) checks `!silent && (primaryAction == .start || primaryAction == .resume)`. After route loss, `phase == .paused`, `primaryAction == .review` (because `!silent && !message.isEmpty` at line 196). So `playAudioFromControl()` returns early — **Lock Screen Resume is blocked**. ✅
- **Gap (Android):** `GroundingPlaybackService` shows media controls with Play action when `paused == true` (line 102–106 keeps service alive for 5 min). `MediaSession.Callback.onPlay()` dispatches `InterventionEvent.Resume` (line 125). Coordinator `dispatch(Resume)` at line 71 calls `play(active.plan, active.positionMs, resume = true)`. This re-evaluates `SafetyGate` at line 133–141. If `outputAllowed(plan)` fails (route not private), `SafetyGate` blocks → coordinator pauses again with "Audio unavailable. Check your headphones or choose silence." ✅ **But:** The media notification shows Play as available. User taps it → brief attempt → immediate block. No audio leaks. ✅
- **Gap (Watch):** `WristSession` receives snapshot with `state = .paused`, `message = "Audio output changed..."`. Watch UI shows Resume button. Tap → `command(.resume)` → `Bridge.ask` → `Session.handle(.resume, ...)` → guard `canContinue = (!silent || foreground) && primaryAction != .review`. After route loss, `silent == false` (mode still Spatial), `foreground == false`, `primaryAction == .review` → `canContinue == false` → Resume ignored. ✅
- **Critical gap (iOS Lock Screen Play from `.home`):** If the person had *ended* the session (Stop) after the leak, then later taps Lock Screen "Play Cove" (`PlayCoveAudio`), `playAudioFromControl()` allows `.start` from `.home` (line 212). It calls `performPrimaryAction()` → `start()`. `start()` calls `sound.prepare()` → `sound.schedule()` → plays chimes. `sound.prepare()` sets `activeOutput = routeID` (now built-in speaker). `Sound.eligible == false` but `prepare()` doesn't check it. Chimes play through speaker. **Voice is blocked** (`sound.canSpeak == false` at line 251), but Spatial chimes leak. ❌

**Start → cues → immediate Stop (actual leak path).**
1. Session running (Spatial + voice, headphones confirmed).
2. Headphones die → `routeChangeNotification` → `outputChanged()` → `pause("Audio output changed...")`, `voice = false`, `sound.revoke()`.
3. Person sees Lock Screen notification showing "Play" (because `paused`, media session active).
4. Taps Play → `PlayCoveAudio.perform()` → `playAudioFromControl()` → `start()` (since `primaryAction == .start` from `.home`? No, phase is `.paused`, so `primaryAction == .review` → blocked. **But if they had tapped Stop first**, phase becomes `.home`, `primaryAction == .start` → `playAudioFromControl()` → `start()` → chimes play through speaker).
5. Spatial chimes (mono) play through built-in speaker at `volume = 0.38`.
6. Person hears leak, taps Stop → `home()` → `halt()` → audio stops.

**Failure modes.**
| # | Trigger | Symptom | Root cause (code) |
|---|---------|---------|-------------------|
| F1 | Headphones lost mid-session, user taps Stop, then later taps Lock Screen "Play Cove" | Spatial chimes play through built-in speaker | `playAudioFromControl()` allows `.start` from `.home` without re-checking route privacy. `Sound.prepare()` doesn't verify `eligible`. |
| F2 | Headphones lost, user taps Lock Screen Play while still paused (not Stopped) | Play button shows but tap does nothing (correctly blocked) | `primaryAction == .review` blocks `playAudioFromControl()`. Not a leak, but confusing UI. |
| F3 | Android: headphones lost, user taps media notification Play | Brief Resume attempt → SafetyGate blocks → pauses again | `Media3GroundingPlayer.outputAllowed()` returns false → `SafetyGate.Block(UNSAFE_ROUTE)` → coordinator pauses. No leak. |
| F4 | Android: `isVerifiedPrivateBluetoothHeadphones` always `false` (no BLUETOOTH_CONNECT permission) | Even confirmed headphones classified as `SHARED_OR_UNKNOWN` unless wired or BLE/hearing aid | `AudioRouteClassifier.classify()` line 87: unverified A2DP → conservative. Voice always blocked on Bluetooth. Chimes allowed only if `manualChimes && VOICE_FREE && BUILT_IN_SPEAKER`. |

**Reproducible steps (simulated, no hardware).**
1. iOS simulator: Start 90s Spatial + voice session. Simulate `AVAudioSessionRouteChangeNotification` with `oldDeviceUnavailable` and new route = built-in speaker. Verify `phase == .paused`, `voice == false`, `sound.canSpeak == false`.
2. Tap Stop → `home()`. Verify `phase == .home`.
3. Simulate Lock Screen `PlayCoveAudio` intent (AppIntents test harness). Verify `start()` called, `sound.schedule()` succeeds, chimes play (check `track?.play()` called).
4. Android unit test: `Media3GroundingPlayerTest` with `plan.voice = true`, `route = BUILT_IN_SPEAKER`. Verify `outputAllowed()` returns false. `SafetyGateTest` with `request.voiceConnection != connection.privateRevision` → `Block(UNSAFE_ROUTE)`.
5. Android integration: `GroundingPlaybackService` with paused session, route change to speaker. Verify media notification Play tap → `Resume` dispatched → coordinator pauses again with message.

**Measurable pass condition.**
- **iOS:** After route loss → Stop → Lock Screen "Play Cove": no audio starts (chimes or voice). `Sound.prepare()` or `start()` returns early or throws when `!Sound.eligible`. Test: AppIntents harness + mock `AVAudioSession` returning built-in speaker. Pass if `track == nil` after `playAudioFromControl()`.
- **Android:** After route loss → media notification Play: no audio starts. `SafetyGate` blocks, coordinator pauses. Test: `DefaultInterventionCoordinatorTest` with `route = BUILT_IN_SPEAKER`, `plan.mode = SPATIAL`. Pass if `state.value` is `Active(paused=true, message="Audio unavailable...")`.
- **Watch:** After route loss, Watch Resume tap ignored. Test: `WristSession` with snapshot `.paused`, `command(.resume)` → `Bridge.ask` returns snapshot with `.paused` (no state change).

**Assumptions.**
- iOS `AVAudioSession` route change notification fires reliably on headphone disconnect.
- Android `AudioManager.ACTION_AUDIO_BECOMING_NOISY` and device callbacks fire.
- User has previously confirmed headphones for voice (`Sound.canSpeak` was true).
- Lock Screen media controls reflect `MediaSession` state (Play shown when paused).
- No car-mode or multi-output routing (single output at a time).
- `INTERNET` stripped — no remote logging of route changes.

**Research question (for Research 2).**
> **Evidence:** On physical iOS devices (iPhone 15/16, iOS 17/18), does `AVAudioSessionRouteChangeNotification` with `oldDeviceUnavailable` fire *before* audio begins routing to the built-in speaker, or is there a race window where the first few milliseconds of a Resume/Start play through the speaker? **Smallest change:** In `Session.playAudioFromControl()`, add `guard sound.eligible else { return }` before `performPrimaryAction()`. In `Sound.prepare()`, throw if `!eligible`. **Test:** 10 physical runs per device: start session, pull headphones, tap Stop, tap Lock Screen Play. Measure with external microphone whether any chime audio emits from speaker. Pass: 0/10 runs with audible leak. Fail: any leak.

**Checkpoint — P1.**
- **Findings:** iOS Lock Screen `PlayCoveAudio` can start a *new* session from `.home` after a route loss + Stop, bypassing route privacy check. Spatial chimes would leak through speaker. Voice is blocked by `canSpeak == false`. Android blocks correctly via `SafetyGate` re-evaluation on Resume. Watch blocks via `canContinue` guard. The leak path requires: route loss → user taps Stop → later taps Lock Screen Play.
- **Open questions:** (1) Does `AVAudioSession` race allow brief speaker output on route change? (2) Should `PlayCoveAudio` be restricted to only resume, never start new? (3) Android unverified A2DP blocks voice always — is this acceptable for Bluetooth headphones without `BLUETOOTH_CONNECT` permission?
- **Exact next action:** Research 2 to verify iOS route-change race on hardware and test `sound.eligible` guard in `playAudioFromControl()`. Hole finder 2 to challenge the Stop → Lock Screen Play leak path and Android unverified Bluetooth voice block.
- **Marked for:** Research 2 (iOS route-change race, Lock Screen Play guard), Hole finder 2 (Stop→Play leak, Android Bluetooth voice block).

---

## P2 — Unexpected cue distracts in a quiet setting

**Situation.** A person is in a quiet library study room, phone on the table, running a 30-second Centered session (no voice, chimes only). They chose Centered to avoid spatial movement. At ~10s (start of SENSORY_GROUNDING phase), the anchor prompt appears: "Notice your hands." (text only, Centered mode). At ~20s (REORIENTATION phase), the room prompt: "Listen to the room." A sudden loud chime from a *nearby* phone (another person's Cove session, or a notification sound from any app) coincides with the room prompt. The person, already hypervigilant in the quiet space, startles — the external sound blends with the expected "listen to the room" cue, causing a spike of distress. They tap Stop immediately.

**Goal.** Ensure that cues (chimes, prompts) are predictable, distinguishable from ambient sounds, and never amplify distress in quiet settings. The "listen to the room" prompt should not coincide with a chime that could be confused with an external sound.

**Remaining capability.**
- Can see the screen (text prompts visible), tap Stop.
- Cannot control ambient sounds or other people's devices.
- Hearing intact; hypervigilance makes unexpected sounds more salient.

**Device readings & limits.**
- iOS: `CuePlan.cues` for 30s Centered (no voice): section 0 chimes at ~0.18s, 2.94s, 5.7s, 8.46s (third = 10s). Section 1 chimes at 10.18s, 14.78s. Anchor cue at 10s (third). Room cue at 20s (2*third). Finish chime at 27.35s (length - 2.65). **No chime at 20s** — the room prompt is silent text. The finish chime at 27.35s is the last sound.
- Android: `CovePlan.cues()` matches: 180ms, 2940ms, 5700ms, 8460ms (section 0); 10180ms, 14780ms (section 1); 20000ms (anchor prompt time, no chime); 27350ms (finish chime).
- **Gap:** The "listen to the room" prompt (at 2/3 duration) has *no accompanying chime* in Centered/Silent modes. The finish chime at duration - 2.65s is the final sound. In Spatial mode, section 1 chimes continue until ~third - 0.85s (so up to ~9.15s in section 1, i.e., up to ~19.15s). The room prompt at 20s is silent. **But:** If duration = 30s, section 1 chimes stop at ~19.15s. Room prompt at 20s is text only. Finish chime at 27.35s.
- **Critical gap:** The finish chime (262 Hz, centered, gain 0.6) at 27.35s in a 30s session is a *soft, centered tone* that could be mistaken for an ambient sound (e.g., HVAC, distant phone). In a quiet room, this final chime is the only sound near the end. If an external sound occurs at the same time, the person cannot distinguish "this is the exercise ending" from "something happened."
- **Gap (voice mode):** With voice on, `sound.say("room")` plays at 20s (promptTime index 2). The room prompt is spoken. Then finish chime at 27.35s. The spoken "room" cue is distinct, but the finish chime remains ambiguous.

**Start → cues → immediate Stop (distress path).**
1. Start 30s Centered (no voice). Chimes at 0.18, 2.94, 5.7, 8.46, 10.18, 14.78s.
2. At 10s: text "Notice your hands." appears.
3. At 20s: text "Listen to the room." appears. **No chime.**
4. At ~20s: external loud sound (coincidence).
5. Person startles, associates external sound with "listen to the room" instruction.
6. At 27.35s: finish chime plays (soft, centered). Person may interpret as another external sound.
7. At 30s: session ends, "Take your time." Person taps Stop (already stopped).

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | External sound coincides with silent "Listen to the room" prompt (20s) | Person believes the external sound *is* the cue, distress spikes | No auditory marker for the room prompt in Centered/Silent. The instruction "listen to the room" invites attention to ambient sound, but provides no boundary between exercise and environment. |
| F2 | Finish chime (27.35s) mistaken for ambient sound | Person doesn't recognize session ending, continues listening | Finish chime is soft (gain 0.6), centered, same timbre as section 1 chimes. No distinct "ending" signature. |
| F3 | Spatial mode: section 1 chimes continue until ~19.15s, room prompt at 20s | Last spatial chime at 19.15s, then 0.85s silence, then room prompt. Gap may feel abrupt. | `CuePlan` stops chimes at `third - 0.85s`. The 0.85s gap before room prompt is intentional but unmarked. |
| F4 | Taps mode: haptic cues at same times as chimes. No sound. | External sound during "listen to the room" has no exercise sound to distinguish it from. | Taps mode is silent by design. The distress is from the *instruction* to listen, not from a cue. |

**Reproducible steps (simulated).**
1. iOS/Android unit test: `CuePlan(duration:30, spatial:false, spoken:false)`. Verify `cues` array has no entry at 20s (room prompt time). Verify finish chime at 27.35s.
2. Simulate `Session.advance()` at `time = 20s`. Verify `step = 2`, `instruction` returns `("Listen to the room.", "As the chimes fade, listen for one sound in the room.")` (Centered, non-silent).
3. Simulate `time = 27.35s`. Verify `cursor.take(at: 27.35)` returns finish `Cue(pitch: 262, side: 0, gain: 0.6)`.
4. Android: `CovePlan(duration=30, mode=CENTERED).cues()` → verify same times.

**Measurable pass condition.**
- **Distinct ending cue:** Finish chime must be perceptibly distinct from section chimes (different pitch, timbre, or envelope) so a person in a quiet room can recognize "exercise ending" vs. ambient sound. Test: Spectral analysis of `cove_30_centered_plain` — finish chime (last 2.65s) should have unique spectral centroid or envelope vs. earlier chimes.
- **Room prompt boundary:** In Centered/Silent, the "Listen to the room" prompt (at 2/3 duration) should have a subtle auditory marker (e.g., a very soft 50ms tone at 0.2 gain) to demarcate "exercise sound" from "room sound." Test: Add marker, run 10 simulator sessions, verify `CueCursor` delivers it at `2*third`.
- **No cue collision:** For all durations (30, 90, 180) and modes (Spatial, Centered, Taps, Silent), no chime should fall within ±500ms of the room prompt time (2*third). Test: `CuePlan` property test across all configs. Pass: 0 collisions.

**Assumptions.**
- Person is in a quiet environment where ambient sounds are rare and salient.
- Hypervigilance makes unexpected sounds more likely to be misattributed.
- The "listen to the room" instruction is meant to shift attention outward, not to blend with the exercise sounds.
- Centered mode chimes are mono (side=0) — no spatial cues to distinguish them from a centered ambient sound.
- Finish chime at 262 Hz (C4) is lower than section chimes (330, 392, 294 Hz) but same timbre.

**Research question (for Research 2).**
> **Evidence:** In a quiet environment, can people reliably distinguish the finish chime (262 Hz, gain 0.6, 2.65s before end) from an ambient sound of similar pitch? Does adding a brief (50ms), low-gain (0.15) boundary tone at the room prompt (2*third) reduce misattribution of external sounds to the exercise? **Smallest change:** In `CuePlan.cues`, add a boundary `Cue(at: 2*third, pitch: 1000, side: 0, gain: 0.15)` for Centered/Silent modes. In `Media3GroundingPlayer`, render this as a 50ms sine burst. **Test:** Simulator A/B: 20 sessions with boundary tone, 20 without. Inject synthetic external sound at 2*third ± 1s. Measure: proportion of sessions where `Trace.note` shows "room-boundary" delivered vs. not. Pass: boundary tone delivered in 100%, external sound injection logged separately. Human study needed for distress measure (out of scope for synthetic test).

**Checkpoint — P2.**
- **Findings:** The "listen to the room" prompt has no auditory marker in Centered/Silent modes, creating an unbounded transition from exercise sounds to ambient sounds. The finish chime is soft and similar to earlier chimes, not distinctly "ending." Spatial mode has a natural 0.85s gap before room prompt, but no marker. Taps mode has no sound at all — the instruction alone creates the vulnerability.
- **Open questions:** (1) Is a boundary tone at the room prompt clinically appropriate or does it defeat the purpose of "listening to the room"? (2) Should the finish chime be a distinct timbre (e.g., longer decay, different waveform)? (3) Does the current design assume the person *wants* the boundary to be permeable?
- **Exact next action:** Research 2 to review clinical grounding literature on "permeable vs. bounded" exercise endings. Hole finder 2 to challenge the finish chime ambiguity and the room-prompt boundary gap in quiet settings.
- **Marked for:** Research 2 (clinical boundary design), Hole finder 2 (finish chime ambiguity, room-prompt boundary).

---

## P3 — Gentle haptics, eyes off screen, cue missed

**Situation.** A person is on a crowded subway, standing, holding a strap with one hand, phone in the other hand (screen off, in palm). They start a 90-second Taps session (haptics only, no sound) from the widget. The phone is against their leg, not in a pocket. They close their eyes to reduce visual overwhelm. The session runs: haptic taps at each chime time (section 0: ~0.18s, 2.94s, 5.7s, 8.46s... section 1: ~30.18s, 34.78s... anchor at 30s, room at 60s, finish at 87.35s). At ~45s (mid-section 1), the train brakes hard — a strong vibration through the floor/strap. The person cannot distinguish the exercise tap (soft, `UIImpactFeedbackGenerator(style:.soft, intensity:0.55)`) from the train vibration. They miss the anchor cue at 30s and the subsequent taps. At 60s, the "Listen to the room" prompt (text on screen, but eyes closed) is missed. They only realize the session ended when they open eyes at the station and see "Take your time." They wanted the haptic rhythm to anchor them, but it was lost in ambient vibration.

**Goal.** Ensure that haptic cues in Taps mode are distinguishable from common ambient vibrations (transport, walking, machinery) when the user has eyes off screen, or provide a fallback (auditory, visual) that doesn't require looking.

**Remaining capability.**
- Can feel haptics through phone in hand.
- Cannot see screen (eyes closed).
- Can hear ambient sound (train, announcements).
- One hand occupied (holding strap), one hand holding phone.
- Can tap Stop if they find the phone screen (but eyes closed).

**Device readings & limits.**
- iOS: `WristSession` plays `WKHapticType.click` at each cue (max 1 per poll, `maxLate = 0.15s`). Phone plays `UIImpactFeedbackGenerator(style:.soft, intensity:0.55)` at each cue if `foreground && (mode == .taps || (phoneTaps && !silent))` (Session.swift line 288). **Gap:** `phoneTaps` defaults to `false` (UserDefaults). Taps mode only triggers phone haptics if `mode == .taps` AND `foreground == true`. If phone is background (screen off), `foreground == false` → **no phone haptics**. Only Watch haptics fire. Watch `WKHapticType.click` is a light tap — similar magnitude to train vibration.
- Android: `VibratorHapticPlayer.tap()` uses `VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)` (light tick). `DefaultInterventionCoordinator.tick()` delivers haptic cue at `cues[next]` if `plan.vibrates && time - at <= 150ms` (line 204–206). `plan.vibrates` is true for `TAPS` or `(audible && taps)` (CovePlan line 24). **Gap:** Android `VibrationEffect.EFFECT_TICK` is a single weak tick. No pattern, no amplitude modulation. Easily masked by train vibration.
- **Critical gap (both):** No "distinctive pattern" for anchor/room/finish cues. All cues are identical taps/ticks. The person cannot tell "this is the anchor cue (notice hands)" vs. "this is a regular chime tap" vs. "this is the finish." The semantic meaning is only on screen (text), which requires eyes.
- **Gap (Watch):** `WristSession` taps at each phone cue (via `Bridge.send(snapshot)` → `WristSession.running` → `tick()` polls every 40ms, delivers `WKHapticType.click`). If Watch is not worn or off wrist, no haptics. If phone is background, Watch still gets cues (via `applicationContext`). But Watch tap is weak.
- **Gap (Stop accessibility):** Eyes closed, phone in hand, screen off. To Stop, must wake screen, find Stop button. No haptic Stop trigger (e.g., squeeze, double-tap back, voice).

**Start → cues → immediate Stop (missed cues path).**
1. Start 90s Taps from widget. Phone screen off (background), in hand.
2. `foreground == false` → phone haptics disabled (iOS). Watch haptics only.
3. Taps at ~0.18, 2.94, 5.7, 8.46... 30.18, 34.78... (every ~2.76s section 0, ~4.6s section 1).
4. At 30s (anchor time): text "Notice your feet." on screen (eyes closed). Tap delivered (same as others).
5. At 45s: train brakes → strong vibration. Person cannot distinguish exercise tap from train.
6. At 60s (room): text "Listen to the room." (eyes closed). Tap delivered.
7. At 87.35s (finish): tap delivered. No distinct "ending" pattern.
8. Person opens eyes at station → sees "Take your time." Session already complete.

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Phone background (screen off) in Taps mode | No phone haptics, only Watch | `Session.advance()` line 288: `foreground && (mode == .taps || ...)` |
| F2 | Watch not worn / off wrist / dead battery | Zero haptics | `WristSession` requires `isReachable` and `WKExtendedRuntimeSession`. |
| F3 | Ambient vibration (train, bus, walking) masks `WKHapticType.click` / `EFFECT_TICK` | Cues missed, no semantic distinction | All cues identical weak taps. No pattern encoding phase (orientation/grounding/reorientation). |
| F4 | Eyes closed, need to Stop | Must wake screen, find button | No eyes-free Stop gesture (squeeze, double-tap back, voice "Stop Cove"). |
| F5 | Android `EFFECT_TICK` is single weak pulse | Even less distinct than iOS soft impact | `VibratorHapticPlayer.tap()` uses predefined `EFFECT_TICK`. No custom waveform. |

**Reproducible steps (simulated).**
1. iOS: `Session` with `options.mode = .taps`, `foreground = false`. Advance to 30s. Verify `UIImpactFeedbackGenerator` NOT called (check `Trace.note` for "phone" cues — only Watch `direction`/`pulse` increment).
2. iOS: `WristSession` with snapshot `plan.mode = .taps`. Simulate `tick()` at cue times. Verify `WKHapticType.click` called for each cue (no pattern variation).
3. Android: `CovePlan(duration=90, mode=TAPS).vibrates == true`. `DefaultInterventionCoordinator.tick()` at cue times → `haptics.tap()` called. Verify `VibratorHapticPlayer.tap()` calls `vibrator.vibrate(VibrationEffect.EFFECT_TICK)`.
4. Simulate ambient vibration: inject synthetic "train brake" vibration at 45s (high amplitude, 500ms). Compare to exercise tap (low amplitude, ~10ms). No code distinguishes them.

**Measurable pass condition.**
- **Phone haptics in background (iOS):** Taps mode should deliver haptics even when `foreground == false` (phone in hand, screen off). Test: `Session` with `mode = .taps`, `foreground = false`, advance through cues. Pass: `UIImpactFeedbackGenerator.impactOccurred()` called at each cue time.
- **Distinctive anchor/room/finish patterns:** Anchor cue (at `third`) = double-tap (two taps 100ms apart). Room cue (at `2*third`) = triple-tap. Finish cue = long buzz (500ms). Test: `CuePlan` extended with `pattern` field, `CueCursor` delivers pattern, `Session.advance()` / `DefaultInterventionCoordinator.tick()` plays pattern. Pass: unit test verifies pattern sequence for 90s Taps.
- **Eyes-free Stop (both):** Double-tap back of phone (iOS `UIEvent.subtype == .shake`? No — `UIAccessibility` custom action) or squeeze (Android `GestureDetector`?) or voice "Stop Cove" (Siri/Assistant). Test: Accessibility action registered, triggers `home()`/`Stop` without screen on.

**Assumptions.**
- Phone held in hand (not pocket) — haptics perceptible.
- Watch may or may not be worn.
- Ambient vibration (transport) is low-frequency, high-amplitude; exercise taps are high-frequency, low-amplitude.
- User prefers eyes-closed operation during distress.
- `phoneTaps` setting is off by default (UserDefaults).
- No microphone access — cannot use "Hey Siri" / "Hey Google" for Stop without prior setup.

**Research question (for Research 2).**
> **Evidence:** Can a distinctive haptic pattern (double-tap for anchor, triple-tap for room, long buzz for finish) be reliably distinguished from transport vibration (subway brake, bus rumble) when the phone is held in hand, eyes closed? What is the minimum pattern complexity (number of taps, interval, amplitude) that achieves >90% recognition in a simulated vibration environment? **Smallest change:** Extend `Cue` / `CovePlan.cues()` to include `pattern: TapPattern` (enum: SINGLE, DOUBLE, TRIPLE, LONG_BUZZ). Modify `Session.advance()` (iOS) and `DefaultInterventionCoordinator.tick()` (Android) to play pattern via `VibratorHapticPlayer.playPattern(pattern)`. **Test:** Synthetic vibration test harness: inject `CHirp` train vibration (recorded or simulated 1-5 Hz, 0.5-2g) + exercise patterns. Run 1000 Monte Carlo trials. Measure pattern classification accuracy (matched filter). Pass: anchor pattern (DOUBLE) recognized ≥90% at SNR -10dB. Fail: <80% or requires SNR >0dB.

**Checkpoint — P3.**
- **Findings:** Taps mode fails silently when phone is background (iOS) — only Watch haptics fire. All haptic cues are identical weak taps/ticks with no semantic encoding of phase. Eyes-free Stop is unavailable. Android `EFFECT_TICK` is weaker than iOS soft impact. The person in the scenario misses anchor/room cues because they're indistinguishable from train vibration and from each other.
- **Open questions:** (1) Should Taps mode force `foreground = true` (keep screen on) or deliver haptics in background? (2) Is a distinctive pattern clinically appropriate or does it add cognitive load? (3) Eyes-free Stop: double-tap back (iOS 16+ Back Tap), squeeze (Pixel), or voice — which is most reliable in distress?
- **Exact next action:** Research 2 to test haptic pattern discriminability under simulated transport vibration. Hole finder 2 to challenge background Taps silence, identical-cue ambiguity, and eyes-free Stop gap.
- **Marked for:** Research 2 (haptic pattern discriminability), Hole finder 2 (background Taps, cue ambiguity, eyes-free Stop).

---

## Handoff — Highest impact gap and test

**Highest impact gap:** **P1 Lock Screen Play after route loss + Stop → Spatial chimes leak through speaker.** This is a direct privacy violation: spoken content is blocked, but Spatial chimes (which the user chose for privacy/directionality) play through the built-in speaker after a headphone disconnect + Stop → Lock Screen Play sequence. The user believes the session is over (they tapped Stop), but a later Lock Screen tap restarts audio on a non-private route. Affects iOS only; Android blocks correctly via SafetyGate re-check.

**Recommended test:** Research 2 to run 10 physical iOS runs per device (iPhone 15/16): Start 90s Spatial + voice → pull headphones → tap Stop → tap Lock Screen "Play Cove". Measure with external mic: any chime audio from speaker? Pass: 0/10 leaks. Smallest fix: In `Session.playAudioFromControl()`, add `guard sound.eligible else { return }`. In `Sound.prepare()`, throw `PlaybackIssue.unavailable` if `!eligible`.

**Secondary gap:** **P3 Taps mode silence in background + identical cues + no eyes-free Stop.** The person relying on haptics with eyes closed gets no phone haptics (iOS background), weak Watch taps, no semantic pattern, and no way to Stop without looking. This defeats the core promise of "eyes-off grounding."

**Recommended test:** Research 2 synthetic vibration harness for haptic pattern discriminability. Hole finder 2 to enumerate all Taps-mode background/eyes-closed failure paths. Smallest fix: Enable phone haptics in background for Taps mode (`foreground` check removed for `.taps`), add `TapPattern` to `CuePlan`, implement eyes-free Stop via Back Tap (iOS) / squeeze (Android) / voice.

**Tertiary gap:** **P2 Room-prompt boundary ambiguity + finish chime confusion.** In quiet settings, the silent transition to "listen to the room" and the soft finish chime can be misattributed to ambient sounds.

**Recommended test:** Research 2 clinical review of bounded vs. permeable exercise endings. Hole finder 2 to challenge finish chime distinctiveness. Smallest fix: Add 50ms boundary tone at room prompt (Centered/Silent), render finish chime with distinct envelope (longer decay, lower pitch).

---

*End of P1–P3. Checkpoints saved. Ready for Research 2 and Hole finder 2 pickup.*