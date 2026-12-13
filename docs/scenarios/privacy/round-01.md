# P4 — Shared housing, one earbud, no private room

**Situation.** Maya lives in a three-bedroom flat with two flatmates. Walls are thin. She has intermittent dissociative episodes (depersonalization/derealization) that arrive without warning — sometimes mid-conversation, sometimes waking at 3 AM. One wired earbud works; the other channel is dead. She has no room with a door that locks. Her phone is her only grounding tool.

**Ordinary day contrast.** On a calm evening, Maya *chooses* Spatial chimes through the speaker while making tea. She taps the Lock Screen "Play Cove" tile, hears the left→right→center arc, and feels oriented. Deliberate, audible, safe.

**Episode day.** 11:47 PM. Flatmate laughs in the kitchen. Maya feels the room tilt — derealization spikes. She starts a saved 90-second Spatial session (voice off) on the working earbud. At 40 seconds (anchor phase: "Notice your feet"), the earbud cable catches on a drawer and pulls free. The phone pauses: "Audio output changed. Check your headphones before continuing." She is disoriented, heart racing, no private space to re-plug. She reaches for the **most obvious Play control** — the Lock Screen "Play Cove" button (iOS) or Quick Settings tile (Android) — because it's lit, familiar, and requires no unlock.

**Remaining ability.** Can: feel phone in hand, tap a lit button, hear if sound leaks, tap Stop. Cannot: see screen clearly (eyes blurred), find the earbud, speak, navigate menus, distinguish speaker from earbud by feel.

**Steps from lock to Play and Stop.**
- iOS: Lock Screen → press/hold "Play Cove" → chimes start → press/hold again → Stop.
- Android: Swipe down (locked) → tap "Start Cove" tile → media card shows Pause/Stop → tap Stop.

**What the phone can tell.**
- iOS: `AVAudioSession.routeChangeNotification` fired; `sound.eligible == false` (built-in speaker only); `sound.canSpeak == false`; `phase == .paused`; `primaryAction == .review` (blocks Lock Screen Resume). **But** if she had tapped Stop first (phase `.home`), `primaryAction == .start` → `playAudioFromControl()` calls `start()` → `sound.prepare()` does not check `eligible` → Spatial chimes play through speaker.
- Android: `AudioConnectionTracker` reports `BUILT_IN_SPEAKER`; `SafetyGate.outputAllowed()` returns false for Spatial on speaker; media notification Play tap → `Resume` dispatched → `SafetyGate` blocks → pauses again with "Audio unavailable." No leak.

**What the phone cannot tell.**
- Whether the person *intended* speaker playback (ordinary day) vs. reached blindly for the only lit control (episode day).
- Whether the earbud will be reconnected in 5 seconds or 5 minutes.
- Whether a flatmate is listening at the door.

**Smallest measurable privacy check.**
> **Test:** iOS simulator + AppIntents harness. Start 90s Spatial (voice off) → simulate route change to built-in speaker → tap Stop (phase `.home`) → simulate Lock Screen "Play Cove" intent. **Pass:** `sound.prepare()` throws or returns nil; zero `track?.play()` calls. **Fail:** any chime scheduled. **Source-only finding:** `Session.playAudioFromControl()` lacks `guard sound.eligible else { return }`; `Sound.prepare()` does not verify `eligible`. Android blocks correctly via `SafetyGate` re-check on Resume.

**Assumptions.** Route-change notification fires before audio reroutes. User previously confirmed earbud for voice (not required here — voice off). Lock Screen media controls reflect `MediaSession` state. No car-mode or multi-output. `INTERNET` stripped — no remote logging.

**Falsifiable test for Hole Finder 1.** Reproduce the Stop → Lock Screen Play leak on iOS: unit test with mocked `AVAudioSession` returning built-in speaker after route loss. Expect `playAudioFromControl()` to no-op when `!sound.eligible`. Current code: starts playback.