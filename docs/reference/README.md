# Reference specs

These are the source documents the project was scaffolded from. Treat them as input, not as code: they hold open questions, and they don't always agree.

| File | What it is |
|---|---|
| [concept.md](concept.md) | Original product concept: closed-loop detection and the 4-phase audio protocol. |
| [android-architecture.md](android-architecture.md) | Android product spec and technical architecture (v0.1). It revises the concept with feasibility and safety constraints. |

The architecture spec uses a working product name. We've set naming aside, so don't carry that name into code, resources or docs.

## Precedence

**Where the two conflict, the architecture spec wins.** The concept doc describes the original idea, and several parts of it were deliberately narrowed:

| Concept doc says | Architecture spec / our rule |
|---|---|
| Detect global scrolling velocity and typing cadence | Scrolling deferred; typing cadence **excluded** (no custom IME, no accessibility service) |
| Earbud respiration via beamforming microphones | Research only; **no microphone access** |
| Auto-start the full spoken sequence at high confidence | **No automatic spoken interventions** in the initial release; manual-only by default |
| "Trigger confidence" as a probability-like value | Anomaly score on 0–100, **not** a probability of dissociation; abstain on thin data |
| Spoken prompts "must never" reach speakers | Verify the route and stop on unexpected changes, but **don't promise** absolute headphone-only delivery |
| 0.1 Hz pulse to entrain breathing | Optional audio characteristic, not a proven mechanism; no required breath sync |
| Earbud tap to confirm "you're back" | Outcome check via UI; no-response is **unknown**, never recovery |
| Prompts include "keep your eyes wherever they are" etc. | Prompts need clinician and user review before shipping |

If you find a further conflict, note it here in the same PR that makes a decision about it.

## Known issues in the source text

- The anomaly-score formula in `android-architecture.md` §6.4 has escaped backslashes (`\\frac`) and won't render as math. The intended formula is `S = Σ(w·q·f) / Σ(w·q)`, as implemented in `engine/detection/AnomalyScorer.kt`.
- Feature weights, thresholds, windows, cooldowns and retention periods in both docs are **illustrative**. Code that uses them must label them provisional.
