# Modules

Every module applies exactly one base convention plugin from `build-logic`:

| Plugin | Use for |
|---|---|
| `grounding.jvm.library` | Pure Kotlin. No Android SDK. The default for logic. |
| `grounding.android.library` | Android library without UI |
| `grounding.android.compose` | Add on top of an Android library or app to enable Compose |
| `grounding.android.feature` | Feature screens (library + Compose + Hilt + common UI deps) |
| `grounding.android.application` | `app`, `wearable` |
| `grounding.hilt` | Android modules that need Hilt (features get it automatically) |

Namespaces come from the module path: `:engine:safety` → `com.example.grounding.engine.safety`. Don't set `namespace` by hand.

## Inventory

| Module | Type | Responsibility | Phase |
|---|---|---|---|
| `app` | application | Composition root, services, manifest, Hilt wiring | 1 |
| `core:model` | jvm | Shared data types (`SignalEvent`, `GroundingProfile`, `TriggerCandidate`, …) | 1 |
| `core:common` | jvm | Small cross-cutting primitives (`MonotonicClock`) | 1 |
| `core:database` | android | Room; local history and derived features | 2 |
| `core:preferences` | android | DataStore; **non-sensitive** settings only | 1–2 |
| `core:designsystem` | android+compose | Theme, colors, shared components | 1 |
| `engine:sensors` | android | SensorManager, screen state, usage stats → `SignalBus` | 3 |
| `engine:detection` | jvm | `SignalBus` contract, feature windows, `AnomalyScorer` | 3 |
| `engine:calibration` | jvm | Personal baseline (median / MAD), feedback interpretation | 3–4 |
| `engine:intervention` | jvm | State machine, coordinator, player contracts | 1 |
| `engine:safety` | jvm | Safety gate, route model, block reasons | 1 |
| `engine:audio` | android | Media3 playback, route monitor | 1 |
| `engine:haptics` | android | Vibrator patterns | 1 |
| `feature:onboarding` | feature | Consent, headphone check, audio preview | 1 |
| `feature:home` | feature | "Ground me", headphone status, Guardian state. **Reference pattern.** | 1 |
| `feature:grounding` | feature | Active session screen | 1 |
| `feature:guardian` | feature | Monitoring setup | 3 |
| `feature:insights` | feature | Optional history; no scores, no streaks | 2 |
| `feature:settings` | feature | Profiles, automation level, deletion, consent withdrawal | 1–2 |
| `feature:support` | feature | Offline crisis info and trusted contacts | 1 |
| `wearable` | application | Wear OS companion | 5 |
| `benchmark` | android test | Macrobenchmarks against `app` | 1 |
| `testing` | jvm | Fakes and synthetic signal streams for tests | 1 |

## Dependency rules

Reviewers enforce these. A PR that needs to break one needs an ADR.

1. **`core:model` depends on nothing.**
2. **Pure modules** (`core:model`, `core:common`, `engine:detection`, `engine:calibration`, `engine:intervention`, `engine:safety`, `testing`) **never depend on an Android module** and never import `android.*`.
3. **Platform adapters** (`engine:sensors`, `engine:audio`, `engine:haptics`) depend on the pure module that owns the contract they implement, and on nothing in `feature:*`.
4. **Features never depend on other features**, on `app`, or on platform adapters. They may depend on `core:*` and on pure engine modules (usually `engine:intervention` for state and events).
5. **Only `app` depends on everything**, and wiring happens there.
6. **`testing` is `testImplementation` only.** It never appears in a `main` source set.
7. Use `api(...)` only when a module's public signatures expose the dependency's types. Otherwise use `implementation(...)`.

## Adding a module

1. Create `<group>/<name>/build.gradle.kts` with a single convention plugin.
2. `include(":<group>:<name>")` in `settings.gradle.kts`.
3. Put sources under `src/main/kotlin/com/example/grounding/<group>/<name>/`.
4. Add a row to the inventory above, in the same PR.
