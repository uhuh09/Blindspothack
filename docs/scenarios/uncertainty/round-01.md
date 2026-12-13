# U4 — Fluctuating derealization during a video appointment (invented)

**Day sketch.** Alex has a 30-minute video call at 10:00. Derealization builds from 09:45 — surroundings flatten, hands feel distant. They stay on camera, speak and sign when needed, but cannot navigate menus or unlock the phone. Phone is propped on the desk, screen off. Apple Watch on wrist, but heart-rate samples arrive at the phone in 40–90 s batches (background `WCSession` transfer). Saved exercise: 30 s Centered, no voice, Bluetooth headphones confirmed.

**Paired ordinary call.** Same 10:00 call, same posture, same Watch/phone positions. Alex is engaged, no derealization. Readings identical: Watch HR 78→84 bpm (mild anticipatory rise), motion low, phone screen off, propped upright.

**What Alex can do.** Tap the propped phone's screen (one touch), press the Watch side button, say "Hey Siri". Cannot: unlock, swipe, open menus, read text.

**Shortest deliberate Play → Stop.**
- iOS: Press/hold Lock Screen "Play Cove" (1.5 s) → chimes start → press/hold same control → Stop.
- Android: Swipe down Quick Settings → tap "Start Cove" tile → media card Stop.
- Watch: Raise wrist → tap large Start → tap End.

**Three checks that mislead (scripted change at 09:52, receipt times).**
1. **Pulse rise ≥ 8 bpm in two consecutive 30 s windows** — passes at 09:52:30 (Watch HR 78→84). Misleads: ordinary call has same rise.
2. **Phone motion ≤ 0.12 m/s² + upright angle** — passes (propped, still). Misleads: ordinary call identical.
3. **Watch-to-phone receipt within 60 s of sample** — fails (batch delay 40–90 s). Misleads: if a late batch arrives during ordinary call, it retroactively "confirms" a phantom change.

**Timed synthetic falsifier (seed 61001).**
| Window | Call type | Watch HR | Phone motion | Angle | Receipt delay | Detector verdict |
|--------|-----------|----------|--------------|-------|---------------|------------------|
| 09:50  | Dereal    | 78       | 0.08         | 70°   | 45 s          | —                |
| 09:50:30 | Dereal  | 81       | 0.07         | 70°   | 80 s          | —                |
| 09:51  | Dereal    | 84       | 0.06         | 70°   | 60 s          | **Offer at 09:52:30** |
| 09:50  | Ordinary  | 78       | 0.08         | 70°   | 45 s          | —                |
| 09:50:30 | Ordinary | 81       | 0.07         | 70°   | 80 s          | —                |
| 09:51  | Ordinary  | 84       | 0.06         | 70°   | 60 s          | **False offer at 09:52:30** |

Identical observations, identical receipt pattern → same decision. Three checks agree in both.

**Late/absent wrist signal variant.** Watch off wrist 09:48–09:55 (charging). Phone-only windows: motion low, upright, screen off. Detector sees qualifying phone windows but no Watch pair → no combined offer. At 09:56 Watch returns, late batch delivers 09:50–09:55 HR. Receipt at 09:56:30 → combined rule fires for a change that ended 6 min ago. Offer at 09:56:30 during ordinary call.

**Measurable test.** Synthetic paired profiles (16 seeds). Freeze rule: offer if (Watch HR rise ≥ 8 bpm in 2 consecutive windows) AND (phone motion ≤ 0.12, upright) AND (Watch receipt ≤ 60 s). Score: target offers (derealization call), false offers (ordinary call), misses (late/absent Watch). Pass condition: false offers = 0 per 24 h; target offers ≥ 50%; misses counted separately. Current rule: 24/24 matched pairs false (signal-replay.md line 34).

**Assumptions.** Synthetic readings only. No clinical validation. Watch batch delay modeled as uniform 40–90 s. Phone propped = motion 0.06–0.08, angle 70°. Derealization and ordinary calls share identical sensor signatures. Detector runs offline; manual Play/Stop unchanged.

---
Handoff to USEAGENT 1: file `docs/scenarios/uncertainty/round-01.md`. Paired examples: derealization video call vs. ordinary engaged call (identical Watch HR 78→84, phone motion 0.06–0.08, upright, screen off, Watch receipt 40–90 s). Test condition: combined rule with three checks above must yield 0 false offers on paired ordinary call across 16 seeds while retaining ≥ 50% target offers on derealization call. All data invented.