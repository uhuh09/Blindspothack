# 0002. Local-first, with no backend and no network access

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The app handles highly sensitive behavioral and physiological signals from people in vulnerable moments. The intervention must work offline and instantly. The specs call for 100% local processing and no account (architecture spec §14, concept §4).

## Decision

No backend, account, API key, analytics, crash reporting or remote config. The app manifest removes `INTERNET`. Exports are explicit, user-initiated and local.

## Consequences

- No remote crash data: we rely on device testing, local diagnostics and user-exported reports.
- No remote kill switch or config; safety-relevant behavior ships in the binary and changes only with releases.
- Any library that requires network access is out, or needs an ADR that supersedes this one.
