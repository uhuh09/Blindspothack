# P5 — Shared quiet study table, screen reader + braille, Silent mode

**Situation.** Alex sits at a university library study table shared with two strangers. They use VoiceOver with a braille display, feel intermittent derealization, and rely on touch. Their saved Cove session is 90-second Silent (no audio, text prompts only). They want the cues to stay private — nothing spoken aloud, nothing visible on screen to others.

**Ordinary session.** On a calm afternoon, Alex opens Cove, reads the Menu prompts on the braille display, taps the primary button (labeled "Start session, Silent, 90 seconds"), follows the three quiet prompts by touch, and taps "Stop session" when done. Deliberate, private, fully accessible.

**Episode moment.** Mid-morning, the room feels distant. Alex reaches for the phone on the table, finds the primary button by touch, and starts the saved Silent session. At the first prompt (step 0: "Look around. Find an object nearby. Trace its outline with your eyes."), they read it on the braille display. At step 1 (anchor: "Notice your hands. Notice one texture under your fingers."), they read it. At step 2 ("Listen to the room. Notice a sound around you, or a moment of quiet."), they read it. They tap Stop immediately after.

**Setup (once).** iOS: Settings → Accessibility → VoiceOver on, braille display paired. Cove opened once, Silent mode chosen, duration 90s, anchor "hands". Android: TalkBack on, braille display paired. Cove opened once, Silent mode chosen, duration 90s, anchor "hands". Both: Lock screen controls enabled (iOS Play Cove, Android Quick Settings tile).

**Counted actions from lock (episode).**
- iPhone: Wake → VoiceOver focus on "Play Cove" (lock screen) → double-tap → session starts → swipe to Menu → read prompts on braille at each step → double-tap "Stop session" in Menu.
- Android: Wake → TalkBack focus on "Start Cove" tile (Quick Settings, locked) → double-tap → session starts → navigate to Cove notification → double-tap "Stop" action.

**What Cove supplies to accessibility.**
- iOS: `Landing.swift:103-106` — primary button `accessibilityLabel = "Start session" | "Stop session" | "Resume session" | "Check audio output"`, `accessibilityValue` = mode + duration or current instruction text. `Panel.swift:169-171` — Menu rows `accessibilityLabel` = prompt text, `accessibilityValue` = detail. `Session.swift:185-190` — `PrimaryAction` raw values are the labels. `MediaControls.swift` — system media commands use standard labels (Play, Pause, Stop).
- Android: `CoveLanding.kt:154-157` — `contentDescription` = "Start" | "Stop" | "Resume" | "Review", `stateDescription` = mode + duration or pause message. `strings.xml:3-9` — tile "Start Cove", media "Play"/"Pause"/"Stop". `GroundingPlaybackService.kt:199-207` — notification actions use same string resources.

**What the OS might actually speak/show.**
- iOS: VoiceOver reads `accessibilityLabel` + `accessibilityValue` on focus. On lock screen, "Play Cove, button" then value. In app, "Start session, Silent, 90 seconds" → "Stop session, Look around. Find an object nearby…" Braille display mirrors.
- Android: TalkBack announces `contentDescription` + `stateDescription`. Locked tile: "Start Cove, button, Silent, 90 seconds". Notification: "Play, button" / "Stop, button". Braille display mirrors.

**Privacy gap.** In Silent mode, the *instruction text* becomes the `accessibilityValue` (iOS) or `stateDescription` (Android) on the primary button and Menu rows. At a shared table, VoiceOver/TalkBack speech is audible to neighbors unless Alex uses **speech off + braille only** (VoiceOver: "Speech" → "Off"; TalkBack: "Speech volume" → "Match media" + media muted). Cove does not enforce or remind this. The braille display is private by touch.

**Measurable test (source-only).**
> **iOS unit test:** `Session` with `options.mode = .silent`, `phase = .playing`, `step = 0`. Verify `primaryAction == .stop`, `primaryAction.rawValue == "Stop session"`, `accessibilityValue` contains "Look around". **Pass:** Label and value match source. **Fail:** Value exposes anchor text ("Notice your hands") before step 1.
>
> **Android unit test:** `HomeUiState` with `plan.mode = SILENT`, `active = Active(paused=false, message=null)`. Verify `SessionButton` `contentDescription == "Stop"`, `stateDescription` contains "Silent". **Pass:** No instruction text in `stateDescription` while playing. **Fail:** `stateDescription` includes step 0 prompt.

**Passing comparison.** Ordinary session: same labels, same values, same braille output. No difference to the device — only the person's internal state differs.

**Specific inaccessible step (if present).** **iOS lock screen:** `MediaControls.swift` provides no `accessibilityLabel` override for `MPRemoteCommandCenter` commands. System uses generic "Play", "Pause", "Stop". If Alex uses lock screen "Play Cove" to *start* (not resume), the label is "Play Cove" — acceptable. But if they use the in-app primary button, the label changes correctly. **Android lock screen:** Quick Settings tile `contentDescription` is "Start Cove" (string.xml:3) — fixed, does not reflect mode. A silent session started from lock shows "Start Cove" not "Start Cove, Silent". Low risk (no instruction text leaked).

**Evidence limitation.** No physical braille display or screen reader speech output measured. Test relies on source accessibility attributes only. Actual announcement timing, braille refresh rate, and neighbor audibility of speech are unverified.

**Source references.** iOS: `Landing.swift:103-106`, `Panel.swift:169-171`, `Session.swift:162-190`, `MediaControls.swift`. Android: `CoveLanding.kt:126-134,154-157`, `strings.xml:3-9`, `GroundingPlaybackService.kt:199-207`, `CovePlan.kt:23`.