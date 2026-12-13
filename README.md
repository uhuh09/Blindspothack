# Spatial Audio Grounding (working title)

An offline-first, eyes-free grounding companion for Android, for people experiencing depersonalization, derealization (DPDR) and dissociation. The core idea is to remove executive initiation as a prerequisite for getting support: one action, or eventually a consented, carefully gated offer, starts a predictable audio or haptic grounding session.

> **Status:** scaffold only. Nothing is clinically validated. Sensor anomalies are not diagnoses. The product name is undecided: `com.example.grounding` and "Grounding" are placeholders (see [naming](docs/conventions.md#naming)).

## Start here

| If you want to… | Read |
|---|---|
| Understand what we're building and why | [docs/reference/](docs/reference/README.md) (source specs) |
| See how the code is organized | [docs/architecture.md](docs/architecture.md), [docs/modules.md](docs/modules.md) |
| Write code that passes review | [docs/conventions.md](docs/conventions.md), [docs/safety-and-privacy.md](docs/safety-and-privacy.md) |
| Write or run tests | [docs/testing.md](docs/testing.md) |
| Know what's in scope now | [docs/roadmap.md](docs/roadmap.md) |
| Understand why a decision was made | [docs/decisions/](docs/decisions/) |
| Open a PR | [CONTRIBUTING.md](CONTRIBUTING.md) |

## Repository layout

```text
app/            Composition root: Application, MainActivity, services, Hilt wiring
core/           Shared foundations: model, common, database, preferences, designsystem
engine/         Session engine: sensors, detection, calibration, intervention, safety, audio, haptics
feature/        Compose screens: onboarding, home, grounding, guardian, insights, settings, support
wearable/       Wear OS companion (phase 5)
benchmark/      Macrobenchmarks
testing/        Shared fakes and synthetic signal streams
build-logic/    Gradle convention plugins (grounding.*)
docs/           Team documentation and the source specs
```

## Build

Install JDK 17 and Android SDK Platform 35. Set `ANDROID_HOME` to the SDK directory or set `sdk.dir` in `local.properties`. The Gradle wrapper uses Gradle 8.11.1 and selects an installed JDK 17 for its daemon. In Android Studio, select JDK 17 as the Gradle JDK.

```bash
./gradlew build
```

```bash
./gradlew spotlessApply
```

```bash
./gradlew test
```
