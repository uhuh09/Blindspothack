# 0001. Build a native Kotlin modular monolith

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

The app is platform-heavy: foreground services, Media3 sessions, audio routing, sensors, Quick Settings tiles and Wear OS. The specs reject Flutter and React Native for this reason (architecture spec §3).

## Decision

Native Kotlin, Jetpack Compose, Hilt, Coroutines/Flow, organized as one app split into Gradle modules by responsibility (see [modules.md](../modules.md)). Logic that can be pure Kotlin lives in JVM modules with no Android dependency. Shared build configuration lives in `build-logic` convention plugins.

## Consequences

- Detection, calibration, intervention and safety logic are unit-testable on the JVM and can replay synthetic sensor streams.
- Module boundaries enforce the dependency direction (adapters depend on contracts).
- More build files to maintain; convention plugins keep each module's build file to a few lines.
- No iOS reuse. Apple-specific capabilities (AirPods, Apple Watch) are explicitly not dependencies.
