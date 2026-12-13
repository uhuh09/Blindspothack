# 0004. Route every intervention through an independent safety gate, and release manual-first

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

A wrong automatic intervention (spoken audio on a car speaker, an unsolicited prompt while driving, escalation on a noisy score) can cause real harm. Detection isn't validated.

## Decision

- A `SafetyGate` in its own pure module evaluates every intervention request. The coordinator is the only caller of output players, and only after an `Allow`.
- The detector only emits candidates.
- The initial release is manual-only. Gentle check-ins come later; automatic ambient audio is experimental and gated on validation. No automatic spoken interventions in the initial release.

## Consequences

- Phase 1 is useful without any detection.
- Safety rules are testable in isolation and reviewable in one place ([safety-and-privacy.md](../safety-and-privacy.md)).
- Automation features need validation evidence, not just code, before they're enabled.
