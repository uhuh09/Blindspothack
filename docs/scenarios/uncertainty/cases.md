# Uncertainty Cases — U1–U3

Frozen before scoring on December 13, 2026. Each case traces the existing Cove app (iOS `Cove.xcodeproj`, Android `:app`) and docs (`signal-replay.md`, `protocol.md`, `mobile-checks.md`, `safety-and-privacy.md`) for a fictional situation. No devices, builds, real people, private data, extra edits, commits, or delegation.

---

## U1 — Fluctuating all-day symptoms, no clear onset

**Situation.** A person experiences low-level derealization from morning (waking feeling "unreal," surroundings flat). It waxes and wanes through the day — worse during meetings, slightly better on a walk, spikes again at 14:30 during a deadline, eases by evening. There is no single moment they can point to as "onset." They tap Start Cove manually at 14:45 when the spike feels unmanageable. The detector (combined iPhone + Watch rule) has been running all day with synthetic replay-style calibration.

**Goal.** Understand whether the detector can offer a timely invitation *before* the person manually starts, when symptoms fluctuate continuously without a sharp onset. The person wants grounding *before* overwhelm, not after.

**Capabilities.**
- Can tap Start manually at 14:45 (90s Spatial + voice, headphones confirmed).
- Cannot identify a precise onset time — recall is "it's been bad all day, worse at 2:30."
- Watch worn all day, charging 06:30–07:15 and 20:00–21:30. Phone on desk, picked up intermittently.
- Symptoms: continuous low-level unreality with spikes. No clear "change point" for the detector to anchor to.

**Device readings & limits.**
- Watch: `SyntheticChangeDetector` uses 30s windows. Requires 4 consecutive qualifying windows (low motion ≤ 0.12 m/s², ≥ 25s active screen, pulse rise together). Quality ≥ 0.8. 20 clean calibration windows first.
- Phone: motion (accelerometer), screen state (on/off/angle). Same 30s windows.
- Combined rule (protocol.md line 22): both Watch and iPhone rules true in same windows, *received by phone*.
- Watch-to-phone transfer: `WCSession` interactive message or `updateApplicationContext`. Receipt time = when phone processes message, not when Watch sampled.
- Calibration: 20 windows (10 min) clean baseline. If person wakes with symptoms, baseline may already be elevated → pulse rise not detected.
- **Gap (signal-replay.md line 37):** "The rule checks the two minutes before a sustained change. That check reduced control offers from 72 to 24 by withholding all 48 that followed exercise or an earlier pulse rise. It also reduced target offers from 125 to 82, losing 24 after movement and 19 after data loss." Continuous symptoms = no "sustained change" to detect.
- **Gap (signal-replay.md line 35):** "All 24 target replays with a missing reading were missed." Charging gaps = missing windows.
- Coverage (protocol.md line 32): "Coverage is the fraction of scheduled decisions with the required pair of fresh, reliable windows, before any rate limit." Fluctuating symptoms + charging gaps → low coverage.

**Start → cues → Stop (actual: manual at 14:45).**
1. 14:45: Person taps Start widget → 90s Spatial + voice session plays.
2. Cues: chimes at ~0.18s, anchor at 30s ("feet"), room at 60s, finish at 87.35s.
3. Person stops early at 65s (feels grounded enough).

**Detector path (what *could* have happened).**
- Morning (07:15–12:00): Watch charging 06:30–07:15 → first 10 min post-charge = calibration. Symptoms present during calibration → baseline elevated → no pulse rise detected later.
- Midday (12:00–14:30): Person at desk, phone screen on, Watch on wrist. Low motion, screen active, but pulse *already elevated* from morning → no relative rise → no qualifying windows.
- 14:30 spike: Pulse rises further, but motion increases (typing, stress movement) → motion > 0.12 → windows disqualified.
- 14:45 manual Start: Detector never offered. Person started manually.

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Symptoms present during calibration (07:15–07:25) | Baseline captures elevated pulse → later rises not "relative" | `SyntheticChangeDetector` establishes median/MAD from first 20 clean windows. If symptoms continuous, baseline = symptomatic state. |
| F2 | Fluctuating symptoms, no sharp "sustained change" | Detector waits for 4 consecutive qualifying windows that never arrive | Protocol requires "two consecutive complete windows for the same rule" + 4-window sequence. Fluctuation breaks consecutivity. |
| F3 | 14:30 spike coincides with increased motion (typing, agitation) | Motion > 0.12 m/s² disqualifies windows exactly when pulse rises | `ReplayFilter` withholds if motion exceeds baseline by > 0.40 m/s². Stress movement = false negative. |
| F4 | Watch charging 20:00–21:30 (evening) | Evening symptom window unmonitored | `WCSession` no data during charge. Coverage gap. |
| F5 | Detector offers at 10:00 (false) during a brief calm period | Offer when person feels "okay" → alert fatigue | Control rate 0.20/hr (signal-replay.md line 33). Over 14h = ~2.8 false offers/day. |

**Reproducible steps (simulated, no hardware).**
1. Create synthetic profile: pulse elevated from window 0 (baseline = 78 bpm, symptomatic). Pulse fluctuates 75–85 bpm all day. Motion low except 14:30–14:45 (motion = 0.35). Screen on 90% of windows. Watch charging windows 0–2 (06:30–07:15) and 270–273 (20:00–21:30) = missing.
2. Run `ReplayEvaluationTest` with this profile. Score: target offers (should be 0 — no sustained change), control offers (expected ~2–3 in 14h), coverage (windows with complete pairs).
3. Verify: detector never offers before 14:45 manual Start. Coverage < 80% due to charging + motion gaps.

**Measurable pass condition.**
- For a "continuous low-level + spikes" profile: detector offers **zero** times (correct — no sharp onset to detect). Manual Start at 14:45 succeeds.
- False offers ≤ 0.20 per simulated control hour (per signal-replay.md benchmark).
- Coverage ≥ 80% of scheduled decision windows (protocol.md target) — *fails* here due to charging + motion gaps.
- If a "sustained change" profile is injected at 14:30 (pulse +15 bpm, motion low), detector offers within 3 min (2–3 windows) in ≥ 50% of runs (signal-replay.md line 31: 48.8% detection).

**Assumptions.**
- Calibration always uses first 20 clean windows after app start/boot. No "re-calibration" during day.
- Person's morning symptoms are genuine DPDR, not exercise/caffeine/stress — but detector cannot distinguish.
- Watch charging schedule is typical (morning + evening). Phone on desk = screen on, motion low.
- Combined rule requires *receipt* by phone. Watch-to-phone latency adds 0–30s per window.
- No re-calibration after charging. Missing windows break the 4-window sequence.

**Research question (for Research 3).**
> **Evidence:** In people with continuous/fluctuating DPDR (not discrete episodes), what is the distribution of *symptom change points* that are retrospectively identifiable vs. truly continuous? Does a "sustained change" detector calibrated on a symptomatic baseline ever fire? **Smallest change:** Add a "re-baseline" trigger: if 60 consecutive windows show stable pulse/motion (CV < 5%), re-establish median/MAD. **Test:** Synthetic profile with elevated baseline → 2h stable → sustained +15 bpm rise. Compare detection rate with/without re-baseline. Pass: re-baseline detects the rise in ≥ 50% runs; baseline-only detects in ≤ 10%. Fail: re-baseline increases false offers > 0.10/hr on control profiles.

**Checkpoint — U1.**
- **Findings:** Continuous symptoms break the detector's core assumption (sharp sustained change from a healthy baseline). Calibration during symptoms = elevated baseline = no relative rise detected. Fluctuation breaks the 4-window consecutivity requirement. Charging gaps reduce coverage below 80%. The detector is designed for *episode detection*, not *continuous monitoring with fluctuating severity*.
- **Open questions:** (1) Can re-baselining work without inflating false offers? (2) Should the detector track *symptom severity* (continuous) instead of *change points*? (3) What fraction of real users have continuous vs. episodic patterns?
- **Exact next action:** Research 3 to review clinical literature on DPDR symptom trajectories (continuous vs. episodic) and test re-baselining on synthetic profiles. Hole finder 3 to challenge the "sharp onset" assumption in protocol.md.
- **Marked for:** Research 3 (DPDR trajectory literature, re-baselining), Hole finder 3 (continuous symptom assumption).

---

## U2 — Unreliable recall of onset, Watch off-wrist, readings arrive late

**Situation.** A person feels a DPDR wave building over ~20 minutes while cooking dinner (18:00–18:20). They're moving around the kitchen, phone on counter, Watch *off wrist* on the charger (18:05–18:25, 20 min charge). At 18:22 they notice the wave peak, tap Start manually (30s Centered). Later, asked "when did it start?", they say "around 6:15" but the detector's first qualifying window (low motion, screen off, pulse rise) would have been at 18:08 — *if* the Watch had been on wrist. The Watch data for 18:05–18:25 is missing. Phone data shows motion (cooking) > 0.12 m/s² the whole time.

**Goal.** Quantify how unreliable recall + missing Watch data + late receipt combine to make the detector's "onset" estimate diverge from the person's experience. The person wants to know: *could the detector have warned me earlier?*

**Capabilities.**
- Can tap Start manually at 18:22.
- Recall: "started around 6:15" (±7 min error).
- Watch off wrist 18:05–18:25 (charging). Phone on counter (motion high).
- After 18:25, Watch back on wrist, phone picked up (motion drops, screen on).

**Device readings & limits.**
- Watch: missing 18:05–18:25 (20 min = 40 windows). Before 18:05: on wrist, low motion, pulse rising gradually from 18:00. After 18:25: on wrist, low motion, pulse elevated.
- Phone: on counter 18:00–18:22 → motion high (chopping, stirring) > 0.12 m/s². Screen off. Angle flat. After 18:22: picked up → motion low, screen on, angle upright.
- Combined rule: requires *both* Watch and iPhone rules true in same windows, *received by phone*.
- Receipt time: Watch samples → `WCSession` transfer → phone processes. If Watch off wrist, no samples. If Watch on wrist but phone background, transfer delayed (batch via `applicationContext`).
- **Gap (signal-replay.md line 53):** "A raw candidate starts a 30-minute cooldown even when withheld. Cooldown accounted for 6,358 scored samples." Missing windows → no candidate → no cooldown → but also no detection.
- **Gap (protocol.md line 13):** "Each sample has its own receipt time. Reject missing, implausible, low-quality, future or over-30-second-old data." Watch charging = missing → rejected. Phone motion high → rejected. No qualifying pair.

**Start → cues → Stop (actual: manual at 18:22).**
1. 18:22: Person taps Start widget → 30s Centered session.
2. Cues: chimes at 0.18, 2.94, 5.7, 8.46, 10.18, 14.78s. Anchor at 10s ("hands"), room at 20s, finish at 27.35s.
3. Session completes, person feels grounded.

**Detector path (reconstructed post-hoc).**
- 18:00–18:05: Watch on wrist, low motion, pulse rising (70→82 bpm). Phone on counter, motion high. **No pair** (phone fails motion).
- 18:05–18:25: Watch charging (missing). Phone motion high. **No data** from Watch, phone fails.
- 18:25–18:30: Watch back on wrist, low motion, pulse 85 bpm. Phone picked up, low motion, upright. **First qualifying pair at 18:26** (if pulse rise relative to *pre-charge* baseline). But baseline was 70 bpm at 18:00 → +15 bpm rise. However, 20-min gap breaks consecutivity (need 4 consecutive windows).
- 18:30+: If stability continues, detector *might* offer at ~18:32 (4 windows after 18:26). **10 minutes after manual Start.**

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Watch off wrist during symptom buildup (18:05–18:25) | No pulse data for critical 20 min | `WCSession` no data when Watch charging. `SyntheticChangeDetector` requires pulse input. |
| F2 | Phone motion high during buildup (cooking) | iPhone rule fails motion check | Protocol: low motion ≤ 0.12 m/s². Cooking = 0.3–0.8 m/s². |
| F3 | Recall says "6:15", detector's first qualifying pair at 18:26 | 11-minute discrepancy between recall and detector | Recall error + missing data + motion interference. Detector's "onset" = receipt time of 4th qualifying window. |
| F4 | 30-min cooldown triggered by a spurious candidate at 17:50 | Detector silent during 18:00–18:30 buildup | Signal-replay.md: "raw candidate starts 30-min cooldown even when withheld." |
| F5 | Watch-to-phone transfer delayed (background batching) | Receipt time > collection time → latency inflated | `applicationContext` updates batched. `interactiveMessage` only if app foreground. |

**Reproducible steps (simulated).**
1. Synthetic day: Watch on wrist 0–360 (6h), charging 360–400 (20 min), on wrist 400–1440. Phone: high motion 360–400 (counter), low motion 400–1440 (picked up). Pulse: rises 70→85 over 360–400 (Watch missing), stable 85 after.
2. Run detector. Record: first qualifying Watch window, first qualifying phone window, first *paired* qualifying window (same index), receipt time of 4th consecutive paired window.
3. Compare: detector offer time vs. manual Start (18:22) vs. recall ("18:15").
4. Vary: Watch charge duration (10/20/30 min), phone motion level, recall error (±5/10/15 min).

**Measurable pass condition.**
- For this profile: detector offers **after** manual Start (18:22) — correctly, because missing Watch data + phone motion prevent earlier detection.
- Discrepancy (detector offer time – recall) ≥ 10 min in ≥ 90% of runs.
- Coverage during 18:00–18:30 < 50% (charging + motion gaps).
- If Watch had been on wrist *and* phone motion low: detector offers within 3 min of pulse rise (per signal-replay.md 48.8% detection at 2–3 min).

**Assumptions.**
- Watch charging is user-initiated, not predictable by app.
- Phone on counter during cooking is a common "high motion + screen off" pattern.
- Recall error is systematic: people anchor to a noticeable moment (e.g., "when I dropped the spoon") not the gradual onset.
- Combined rule requires *simultaneous* qualifying windows on both devices. No "Watch-only" fallback in combined mode.
- Cooldown applies per-rule. A spurious candidate before 18:00 could silence the detector during buildup.

**Research question (for Research 3).**
> **Evidence:** What is the typical duration and timing of Watch-off-wrist periods during waking hours in people who wear watches for health monitoring? How does this overlap with self-reported symptom onset windows? **Smallest change:** Add a "phone-only provisional" track: if Watch missing > 10 min but phone qualifies (low motion, upright), log a provisional candidate. If Watch returns and confirms within 5 min, promote to offer. **Test:** Synthetic profiles with Watch gaps of 5/10/20/30 min during pulse rise. Measure: detection latency vs. Watch-continuous baseline. Pass: 20-min gap adds ≤ 2 min latency vs. continuous. Fail: gap adds > 5 min or increases false offers > 0.05/hr.

**Checkpoint — U2.**
- **Findings:** Missing Watch data (charging) + phone motion interference + recall error create a triple gap. The detector's "onset" (receipt of 4th paired qualifying window) can be 10+ minutes after the person's recall, and *after* manual Start. The combined rule's simultaneity requirement is brittle when one device has gaps. Phone-only provisional track could bridge Watch gaps but needs validation.
- **Open questions:** (1) How often do Watch charging periods overlap with symptom onset in real use? (2) Is phone motion during cooking/activity distinguishable from "symptom-related agitation"? (3) Should the combined rule allow "Watch missing, phone qualifies → provisional" with a confirm-on-return?
- **Exact next action:** Research 3 to analyze Watch wear-time datasets (e.g., Apple Heart and Movement Study if available) for charging patterns overlapping morning/evening transitions. Hole finder 3 to challenge the combined rule's simultaneity requirement during device gaps.
- **Marked for:** Research 3 (Watch wear-time data, phone-only provisional), Hole finder 3 (simultaneity brittleness).

---

## U3 — Second signal fails to confirm first (identical readings, different cause)

**Situation.** A person has a genuine DPDR spike at 10:00 during a stressful video call (sitting, Watch on wrist, phone on desk). Pulse rises +18 bpm, motion low, screen on → detector qualifies. At 10:03, detector offers "Start your saved grounding exercise?" Person dismisses ("Not now"). At 14:00, they take a brisk 20-minute walk (phone in pocket, Watch on wrist). Pulse rises +20 bpm, arm motion rhythmic → *Watch motion low* (smooth gait), phone motion *moderate* (pocket), screen off. The detector sees: Watch low motion + pulse rise (qualifies), phone moderate motion + upright angle (qualifies intermittently). **Same combined pattern as 10:00.** Detector offers again at 14:08. Person is walking, feeling fine — this is a false offer. The "second signal" (phone) confirmed the first (Watch) in both cases, but for different causes.

**Goal.** Show that a second signal confirming the first does *not* guarantee specificity when everyday activities produce identical multi-signal patterns. The person wants to know: *why did it offer during my walk?*

**Capabilities.**
- Can dismiss offers ("Not now"), tap Start manually when needed.
- Walk at 14:00 is intentional exercise, not distress.
- Video call at 10:00 was genuine distress (DPDR spike).
- Both situations produce: Watch low motion + pulse rise + phone qualifying windows.

**Device readings & limits.**
- 10:00 (video call): Watch on wrist, low motion (sitting), pulse +18 bpm. Phone on desk, screen on, upright, low motion. **Both qualify.** Combined rule → offer at 10:03 (3 min latency, per signal-replay.md median).
- 14:00–14:20 (walk): Watch on wrist, low motion (smooth arm swing RMS ≤ 0.12), pulse +20 bpm. Phone in pocket, screen off, angle varies but often upright (vertical pocket), motion moderate (0.15–0.25). **Watch qualifies continuously. Phone qualifies intermittently** (when upright + motion dips).
- **Gap (signal-replay.md line 34):** "Identical readings with another cause: 24 false invitations in 24 matched replays. The other 216 controls produced zero." The walk *is* a matched control — identical Watch pattern, phone pattern similar enough.
- **Gap (signal-replay.md line 37):** "With identical inputs, tightening the cutoff alone cannot separate a matched pair."
- Protocol.md line 22: Combined rule = both true in same windows. Walk produces overlapping qualifying windows → combined rule fires.
- Cooldown: 30-min cooldown after 10:03 offer. Walk at 14:00 is > 3h later → cooldown expired.

**Start → cues → Stop (actual).**
1. 10:03: Offer appears. Person taps "Not now" → dismissed. Cooldown starts.
2. 14:00–14:20: Walk. Detector evaluates. Offer at 14:08 (8 min into walk).
3. 14:08: Offer appears. Person taps "Not now" → annoyed, feels monitored during healthy activity.
4. No manual Start needed — person feels fine.

**Failure modes.**
| # | Trigger | Symptom | Root cause |
|---|---------|---------|------------|
| F1 | Brisk walk (14:00) produces Watch low motion + pulse rise + phone intermittent qualify | False offer during healthy exercise | Combined rule cannot distinguish "sitting distress + pulse rise" from "walking exercise + pulse rise" when Watch motion is low in both. |
| F2 | Phone in pocket → angle upright + motion moderate → intermittent qualify | Phone signal *sometimes* confirms Watch, enough for combined rule | Protocol: "upright means 35–85°." Vertical pocket = upright. Motion 0.15–0.25 → sometimes ≤ 0.12 (brief pauses). |
| F3 | Cooldown expired (3h gap) | Second offer not suppressed | 30-min cooldown too short for daily rhythm. |
| F4 | Person dismisses both offers → learns "offers are unreliable" | Alert fatigue, trust erosion | 24 false offers in 24 matched replays (signal-replay.md). Every matched pair = false offer. |
| F5 | No third signal (e.g., HRV, skin conductance, microphone) to break tie | Binary confirmation (Watch + phone) insufficient | Detector uses only motion + screen + pulse. No physiological specificity. |

**Reproducible steps (simulated).**
1. Use signal-replay.md matched pair: Scenario 1 (sustained change) and Scenario 5 (same readings, different cause). Seeds 20261213–20261236.
2. Verify: both produce identical Watch pulse/motion sequences. Phone sequences differ only in screen state (on vs. off) and motion level (desk vs. pocket).
3. Run combined rule on both. Record: offer time, latency, whether cooldown suppresses second.
4. Add third signal (synthetic HRV): during video call, HRV drops (stress); during walk, HRV rises (exercise). Test if HRV + combined rule separates them.

**Measurable pass condition.**
- For the matched pair (video call vs. walk): combined rule offers in **both** scenarios (per signal-replay.md: 24/24 matched pairs produce false offers).
- False offer rate during walk: 1 offer per walk episode (cooldown prevents multiple).
- If a third signal (HRV) is added: combined rule + HRV threshold should suppress walk offer in ≥ 80% of runs while retaining ≥ 50% detection on video call. **Not implemented — this is the research gap.**

**Assumptions.**
- Watch motion during smooth walking is genuinely low (arm swing smooth, RMS ≤ 0.12). Verified in signal-replay.md synthetic profiles.
- Phone in vertical pocket registers as upright (35–85°). Motion moderate but with brief dips ≤ 0.12 during gait pauses.
- Cooldown is per-rule, 30 min. Daily activities spaced > 30 min apart → cooldown ineffective.
- No clinical ground truth — "video call distress" and "walk exercise" are author labels, not validated episodes.
- The 24 matched pairs in signal-replay.md are *dependent* (same seeds) — rates have no population interpretation.

**Research question (for Research 3).**
> **Evidence:** Can any *passive* phone/Watch signal (HRV, step cadence regularity, microphone amplitude, GPS speed, screen interaction pattern) distinguish "sitting with pulse rise + low motion" (distress) from "walking with pulse rise + low Watch motion" (exercise) without user input? **Smallest change:** Add `stepCadenceCV` (coefficient of variation of step interval) from Watch accelerometer. Walking = regular cadence (CV < 0.05). Sitting distress = no steps or irregular. In `SyntheticChangeDetector`, require `stepCadenceCV > 0.10` OR `stepCount == 0` for the Watch rule to qualify. **Test:** Synthetic profiles with video call (0 steps, CV = 1.0) vs. walk (120 steps/min, CV = 0.03). Run 16 seeds. Pass: walk offer suppressed in ≥ 13/16 runs; video call offer retained in ≥ 8/16 runs. Fail: walk suppression < 10/16 or video call retention < 6/16.

**Checkpoint — U3.**
- **Findings:** The combined rule's "two signals confirm" logic fails when an everyday activity (brisk walk) produces *identical* Watch patterns (low motion + pulse rise) and *sufficiently similar* phone patterns (upright + intermittent low motion). Signal-replay.md confirms: 24/24 matched pairs produce false offers. Tightening cutoffs cannot separate them (line 37). A third, orthogonal signal (cadence regularity, HRV, context) is needed — but none are currently used.
- **Open questions:** (1) Is step cadence CV reliably computable on Watch in background? (2) Does HRV during exercise vs. distress separate cleanly in real data? (3) Should the detector *never* offer during detected walking (GPS speed > 1 m/s + regular cadence)?
- **Exact next action:** Research 3 to test step cadence CV and HRV as third signals on synthetic profiles and review literature on autonomic signatures of exercise vs. psychological distress. Hole finder 3 to challenge the "two-signal confirmation" claim in protocol.md and marketing.
- **Marked for:** Research 3 (third-signal discriminability, exercise vs. distress autonomic signatures), Hole finder 3 (two-signal confirmation fallacy).

---

## Handoff — Highest impact gap and test

**Highest impact gap:** **U3 — Second signal fails to confirm first (identical readings, different cause).** This is the *core specificity failure* documented in signal-replay.md: 24/24 matched pairs produce false offers. The combined rule (Watch + iPhone) cannot distinguish a genuine DPDR spike (sitting, distress) from a brisk walk (exercise) because both produce low Watch motion + pulse rise + qualifying phone windows. The "confirmation" is illusory — the second signal adds no discriminative power for this matched pair. This directly undermines the detector's credibility: every false offer during healthy activity erodes trust.

**Recommended test:** Research 3 to evaluate third-signal discriminability on synthetic profiles:
- **Step cadence CV** (Watch accelerometer): walking = regular (CV < 0.05), sitting distress = no steps/irregular.
- **HRV** (Watch): exercise = HRV rises (parasympathetic withdrawal then recovery), acute distress = HRV drops (sympathetic surge).
- **GPS speed** (phone): walking > 1 m/s, sitting = 0.
- **Smallest change:** Add `stepCadenceCV` gate to Watch rule: require `stepCadenceCV > 0.10` OR `stepCount == 0`. Test on 16 matched-pair seeds (video call vs. walk). Pass: walk offer suppressed ≥ 13/16, video call offer retained ≥ 8/16.
- **If pass:** Prototype in `SyntheticChangeDetector`, re-run full replay suite. Measure false offer rate on matched pairs + detection rate on target scenarios.
- **If fail:** Document why third signals fail (noisy, unavailable, same problem). Recommend: combined rule *cannot* achieve specificity for matched pairs → detector should not offer automatically; remain manual-only with replay as opt-in demo.

**Secondary gap:** **U1 — Continuous symptoms break the "sharp onset" detector assumption.** Calibration during symptoms = elevated baseline = no relative rise detected. Fluctuation breaks consecutivity. The detector is designed for *episode detection*, not *continuous severity monitoring*. Most impactful for users with persistent DPDR.

**Recommended test:** Research 3 to review clinical literature on DPDR symptom trajectories (continuous vs. episodic prevalence). If continuous is common, prototype re-baselining (60-window stability → re-establish median/MAD) and test on synthetic "elevated baseline + sustained change" profiles.

**Tertiary gap:** **U2 — Missing Watch data + phone motion + recall error = detector onset 10+ min after manual Start.** The combined rule's simultaneity requirement is brittle during device gaps. Phone-only provisional track could bridge but unvalidated.

**Recommended test:** Hole finder 3 to enumerate all combined-rule failure modes during Watch gaps (charging, off-wrist, Bluetooth loss). Research 3 to analyze Watch wear-time datasets for gap patterns overlapping symptom-prone times (morning/evening transitions).

---

*End of U1–U3. Checkpoints saved. Ready for Research 3 and Hole finder 3 pickup.*