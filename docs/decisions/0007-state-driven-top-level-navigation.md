# 0007. Use state-driven top-level navigation with coordinator override

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

Architecture spec §13 defines three primary destinations (**Anchor**, **Insights**, **Settings**) plus offline **Support** and an always-dominant **Active session / Outcome check** experience. `docs/roadmap.md` lists navigation approach as an open decision for multi-screen UI.

In this app, `InterventionCoordinator.state` is the single source of truth for whether a grounding session or outcome check is active. Activity recreation or tab selection must never obscure an active session or delay the Stop control.

## Decision

Use typed state-driven top-level navigation hosted in `MainActivity`:

- When `coordinator.state` is `InterventionState.Active` or `InterventionState.OutcomeCheck`, render `GroundingRoute` full-screen with no bottom navigation chrome.
- Otherwise, render a Material 3 `Scaffold` with a 3-destination `NavigationBar` (`Anchor`, `Insights`, `Settings`) and a back-handled modal overlay for `SupportRoute`.
- Persist the selected top-level tab with `rememberSaveable` across configuration changes.

## Consequences

- **Easier:** Zero string-route boilerplate, compile-time exhaustive `when` routing, no extra navigation graph dependencies, and guaranteed precedence for the active grounding session and Stop control.
- **Harder:** Deep links or multi-level nested back stacks inside tabs are not modeled automatically.
- **Revisit:** If Phase 3+ introduces deep links (e.g. from check-in notifications to a specific Guardian setup flow) or multi-step onboarding/calibration flows, adopt Navigation Compose with typed routes while keeping the coordinator override at the root.
