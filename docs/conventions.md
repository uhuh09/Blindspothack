# Code conventions

These are defaults, not ceremony. If following one literally makes the code worse, deviate and say why in the PR.

## Formatting

- `ktlint_official` style, enforced by Spotless. Run `./gradlew spotlessApply` before pushing.
- The 120-column limit and the other settings live in `.editorconfig`, so don't override them per file.
- Composable functions are PascalCase. ktlint is configured to allow that.

## Packages and files

- The package mirrors the module path: `com.example.grounding.<group>.<module>[.<sub>]`.
- Use one top-level public type per file, named after the type. Small closely related types (a sealed hierarchy, a request/response pair) may share a file.
- Keep types `internal` by default in Android modules. Make them `public` only when another module needs them.

## Naming

The product name is **not decided**. Until it is:

- Use the placeholder `com.example.grounding` (set once as `grounding.namespace` in `gradle.properties`), with `Grounding` as a class prefix only where one is needed (`GroundingTheme`, `GroundingDatabase`).
- Don't use any product name from the reference specs in code, resources or docs.
- Renaming later means changing `grounding.namespace`, the two `applicationId`s, `app_name`, and moving the Kotlin package directories. Keep that list accurate if you add another name-bearing place.

Other naming rules:

- Interfaces get the plain name (`SafetyGate`). The production implementation gets a qualifier that says what it is (`DefaultSafetyGate`, `AndroidAudioRouteMonitor`, `Media3GroundingPlayer`), never `Impl`.
- Fakes are `Fake<Interface>` and live in `:testing` when shared.
- Time fields say which clock they use: `timestampMs` / `untilMs` are monotonic, and `startedAtEpochMs` is wall-clock.

## State and UI (MVI-style)

`feature:home` is the reference implementation. Copy its shape:

| Piece | Rule |
|---|---|
| `XxxUiState` | Immutable `data class`; everything the screen renders |
| `XxxAction` | `sealed interface` of everything the user can do |
| `XxxViewModel` | `@HiltViewModel`; exposes `uiState: StateFlow<XxxUiState>` and `fun onAction(action)` |
| `XxxRoute` | Stateful composable; gets the ViewModel and collects state with `collectAsStateWithLifecycle()` |
| `XxxScreen` | Stateless composable that takes `uiState` and `onAction`, with a `@Preview` |

- ViewModels **observe** engine state and **send** events. They never hold session state themselves.
- No business logic in composables.
- All user-facing text goes in `strings.xml`, never hard-coded. Prompts and copy go through clinician review, and that's much easier when strings live in one place.

## Coroutines and Flow

- Expose state as `StateFlow` and one-off streams as `Flow`. Don't expose `MutableStateFlow`.
- Inject dispatchers or scopes where code needs them; don't hard-code `Dispatchers.IO` deep in logic.
- Don't use `GlobalScope`. Long-lived work belongs to the coordinator or a service scope.
- Test with `kotlinx-coroutines-test` and Turbine.

## Dependency injection

- Hilt is for **Android modules only**. Pure modules use plain constructors and no annotations.
- Bind pure-module contracts to implementations in `app/di/`.
- Prefer constructor parameters over service locators and `lateinit`.

## Error handling and unfinished code

- **No silent fallbacks.** If something can realistically fail, either fail clearly or handle it with a fallback we've chosen on purpose, and comment why that fallback is safe.
- In this domain the safe direction is fixed: when in doubt, **don't play, don't escalate, don't automate**. An unknown setting resolves to `MANUAL_ONLY`. An unknown route counts as not private. Thin data means abstain.
- Use `require(...)` for invalid arguments and `error(...)` / `check(...)` for broken invariants.
- Unimplemented code calls `TODO("Roadmap phase N: what")`. Never leave an empty body that pretends to work.

## Logging

- Never log raw sensor values, feature values, scores tied to a time, feedback answers or anything the user typed. Log event *types* and state transitions only.
- No crash reporters or analytics SDKs; the app has no network access ([ADR 0002](decisions/0002-local-first-no-backend.md)).

## Provisional values

Weights, thresholds, windows, cooldowns, retention periods and durations from the specs are **illustrative**. Wherever one appears in code:

- keep it in a named constant or config object, never inline;
- comment it with its source (e.g. "architecture spec §6.4") and that it is provisional;
- never make it look validated (no `RECOMMENDED_` or `CLINICAL_` names).

## Audio assets

- Bundled audio goes in `engine/audio/src/main/res/raw/` with lowercase snake_case names: `<profile>_<layer>_<variant>.ogg` (e.g. `standard_ambient_bed_v1.ogg`).
- Pre-rendered binaural files must say so in the name (`_binaural`), so nobody enables OEM spatialization on them too.
- Record each asset's source, license and loudness target in `engine/audio/ASSETS.md` (create it with the first asset).

## Accessibility and visual design

- Large touch targets (≥ 48dp; primary actions bigger), TalkBack labels on every interactive element, and support for system font scaling.
- Respect reduced motion. No flicker, parallax, tunnel effects or required breathing animations.
- Use the muted palette from `core:designsystem`, with dynamic color off.
- No streaks, no gamification, no alarming notification styles.

## Comments

Comment intent, constraints and links to the spec (`architecture spec §9`), not what the code obviously does.

## Dependencies

- Every library goes through `gradle/libs.versions.toml`, with no versions in module build files.
- Adding a library needs a one-line justification in the PR, and must not add `INTERNET`, analytics or remote config. The app manifest strips `INTERNET`, but check the merged manifest anyway.
- Bump versions in their own PR, one family at a time.
