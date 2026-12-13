# Safety and privacy rules

These are **review blockers**, not preferences. A PR that breaks one doesn't merge, whatever the test results. Changing a rule needs an ADR and sign-off from the product owner (plus clinical review where noted).

Source: architecture spec §4, §8, §11, §14.

## Intervention safety

1. **Every intervention goes through `SafetyGate`.** No code path calls `GroundingPlayer` or `HapticPlayer` except the coordinator after an `Allow`.
2. **The detector never initiates playback.** It emits `TriggerCandidate`s, nothing more.
3. **Manual-only is the default.** `AutomationLevel.AUTOMATIC_AMBIENT` stays unreachable from the UI until validation (roadmap phase 4+).
4. **No automatic spoken interventions** in the initial release.
5. **Never increase sensory intensity because a score rises.** The score may decide *whether* to offer, never *how strong*.
6. **Stop is always available and always wins.** Stop and route-loss events pre-empt playback commands, and stopping is immediate, with no fade past a user stop.
7. **Never raise system media volume.** Start at the user-previewed gain.
8. **Don't interrupt calls, navigation or other audio** automatically.
9. **Suppress unsolicited interventions in uncertain contexts**, including suspected driving.
10. **Automatic offers have a cooldown and a daily limit** (proposed: 30 minutes; limit configurable). Manual access is never rate-limited.
11. **No response means unknown**, not recovery and not emergency.
12. **Never contact emergency services or trusted contacts automatically** from sensor inference. Crisis info (e.g. US 988, user-selected contacts) is shown, offline-accessible, and one tap away.
13. **Never auto-resume** an interrupted session without user authorization.

## Audio routing

14. **Spoken content only plays on a route classified as private headphones.** Anything else, including Bluetooth car audio, unknown Bluetooth and speakers, is not private.
15. **Stop on unexpected route changes.** Fall back to silent (haptic) grounding only if the user enabled it.
16. **Don't promise** absolute headphone-only delivery in copy or docs. Android routing races exist, so test on real hardware.

## Detection

17. **Missing data contributes no evidence.** If coverage is inadequate, abstain.
18. **Scores aren't probabilities or diagnoses.** UI never shows a "dissociation score".
19. **No accessibility services, custom keyboards, microphone or location access.** Typing cadence is excluded.

## Privacy and data

20. **No network.** `INTERNET` is stripped in the manifest. No backend, account, analytics, crash reporter or remote config.
21. **Raw sensor data stays in bounded, short-lived memory buffers** and is never written to disk. Store only the derived features you need.
22. **Sensitive records are encrypted** with Keystore-backed keys. The approach is an open decision, so don't persist feedback or monitoring data until it's settled.
23. **Backups are disabled** for sensitive data (`allowBackup="false"`).
24. **Users can delete their local data**, and withdrawing consent or a permission stops the related monitoring immediately.
25. **Retention:** proposed 30 days for derived monitoring features; session history is user-controlled.
26. **Exports are explicit and user-initiated only.**
27. **Logs contain no sensitive values** ([conventions](conventions.md#logging)).

## Product and clinical boundaries

28. Framed as a **wellness and grounding aid**, not a diagnostic or treatment. That label isn't a regulatory exemption, so verify Play health policy and obligations.
29. **Scripts and prompts need clinician review** before shipping. Don't require eyes closed or breath synchronization.
30. **Human-subject research needs consent and appropriate ethics review.** Test detection with synthetic streams, not people.

## Reviewer checklist

PRs that touch `engine:*`, `app/service`, `AndroidManifest.xml`, `core:database` or user-facing copy include this in the description (see the PR template):

- [ ] No path to playback or haptics bypasses `SafetyGate`
- [ ] Stop / route loss still pre-empts playback
- [ ] No new permission, network access or persisted raw data
- [ ] Failure paths resolve toward not playing / not automating
- [ ] Provisional values are labeled
- [ ] New user-facing copy is in `strings.xml` and flagged for clinical review if it's a prompt
