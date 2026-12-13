# Roadmap

From architecture spec §15. A phase starts when the previous phase's gate is met, not on a date.

| Phase | Scope | Gate |
|---|---|---|
| **1** | Grounding playback, state machine, safety gate, haptics, Quick Settings tile, Compose UI | Manual MVP |
| 2 | Preferences, feedback, profiles, encrypted local history | MVP expansion |
| 3 | Guardian observation, baseline, scoring, **silent** candidate logging | Research only |
| 4 | Opt-in check-ins, calibration, cooldowns, context suppression | Validation required |
| 5 | Wear OS, biometrics, independent watch haptics | Expansion |
| 6 | Oboe, HRTF convolution, dynamic sound objects, head tracking | Advanced research |

## Phase 1 starting points

These give us a useful app without depending on unvalidated detection:

1. `DefaultInterventionCoordinator`: the §9 transition table, with full unit tests
2. `DefaultSafetyGate` + `AndroidAudioRouteMonitor`
3. `GroundingPlaybackService` + `Media3GroundingPlayer` with one bundled stereo profile
4. `GroundingTileService`
5. `VibratorHapticPlayer` and the silent profile
6. Home, grounding session and support screens

## Open decisions

Each needs an owner and an ADR before the dependent work starts.

| Decision | Blocks |
|---|---|
| Product name | Rename (see [naming](conventions.md#naming)) |
| Encryption approach for Room (whole-DB vs. field-level) | Resolved in [ADR 0006](decisions/0006-field-level-keystore-encryption.md) |
| Navigation approach (Navigation Compose vs. alternatives) | Resolved in [ADR 0007](decisions/0007-state-driven-top-level-navigation.md) |
| `GuardianService` foreground-service type and Play policy eligibility | Phase 3 |
| Minimum coverage for scoring (`ScoringConfig.minCoverage`) | Phase 3 |
| Audio asset production: who records narration, and clinician review of scripts | Phase 1 content |
| Toolchain / dependency versions to standardize on | Reliable builds for everyone |

## Provisional values

These are revisited with implementation tests, user research and clinical input: minimum OS (API 29), feature weights, thresholds (45 / 75), time windows, cooldown (30 min), daily limit, retention (30 days), profile durations and visual direction.

## Unresolved risks

Reliable passive detection, background execution eligibility, private routing guarantees, the clinical value of spatial audio, and real-device battery performance.
