# 0003. Use explainable weighted anomaly scoring before ML

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

Passive detection is unvalidated. Stillness and physiological changes are nonspecific. We need to understand why a candidate fired, and we have no labeled data.

## Decision

Score with `S = Σ(w·q·f) / Σ(w·q)` against a personal baseline (median / MAD), on 0–100. Missing data adds no evidence; below minimum coverage, abstain. The score is never presented as a probability or diagnosis. ML (LiteRT) is optional future work, only after this baseline has been evaluated.

## Consequences

- Every candidate can list its contributing features.
- Weights and thresholds are provisional and must be labeled as such in code.
- Detection relevance and intervention benefit are evaluated separately.
