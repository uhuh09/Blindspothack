# Contributing

## Before you start

1. Read [architecture](docs/architecture.md), [modules](docs/modules.md), [conventions](docs/conventions.md) and [safety and privacy](docs/safety-and-privacy.md).
2. Check the [roadmap](docs/roadmap.md): if the work belongs to a later phase or depends on an open decision, raise it before writing code.
3. For anything beyond a small fix, write a short plan in the issue or draft PR: what changes, why, which modules, and what could break.

## Branches and commits

- Branch from `main`: `<type>/<short-description>`, e.g. `feat/safety-gate-route-check`, `fix/tile-double-start`, `docs/testing-matrix`.
- Keep commits small and logically scoped. Write messages in the imperative mood with a concise one-line summary (`Add route check to safety gate`) and an optional body explaining *why*.
- Never commit secrets, keystores, `local.properties`, real sensor recordings or user data.

## Pull requests

- One concern per PR. Separate refactors, version bumps and behavior changes.
- Fill in the [PR template](.github/pull_request_template.md), including the safety checklist when it applies.
- Before requesting review:

```bash
./gradlew spotlessApply
```

```bash
./gradlew build
```

- New behavior comes with tests; see [testing](docs/testing.md).
- Decisions that are expensive to reverse get an [ADR](docs/decisions/README.md), linked from the PR.

## Review

Reviewers check correctness, module dependency rules and the safety/privacy rules first. Style is the formatter's job, not the reviewer's. Safety and privacy rules are blocking; everything else is a conversation.

Changes to user-facing prompts or session scripts need clinical review in addition to code review.
