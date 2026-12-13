# CLAUDE.md

Android (Kotlin, Compose) grounding app for dissociation/DPDR. The scaffold follows `docs/reference/android-architecture.md`; where it conflicts with `docs/reference/concept.md`, the architecture spec wins (`docs/reference/README.md`).

Read before changing code:

- `docs/modules.md`: module dependency rules (pure modules never import `android.*`; features never depend on features)
- `docs/conventions.md`: state/UI pattern (`feature:home` is the reference), naming, error handling
- `docs/safety-and-privacy.md`: blocking rules; never weaken them without an ADR and an explicit request

Project-specific rules:

- The product name is undecided. Use the `com.example.grounding` placeholder and don't introduce the working name from the reference specs.
- Nothing calls `GroundingPlayer` / `HapticPlayer` except the coordinator after a `SafetyGate` allow.
- Unfinished code uses `TODO("Roadmap phase N: …")`, never an empty body.
- Values from the specs (weights, thresholds, cooldowns) are provisional: named constants, cite the spec section.
- Pure-module contracts are wired in `app/di/`, and pure modules carry no DI annotations.

Commands: `./gradlew build`, `./gradlew test`, `./gradlew spotlessApply`. Gradle wrapper files aren't committed yet (see README).
