# Architecture

Native Kotlin, a modular monolith, local-first, event-driven, with unidirectional data flow. No backend, and no cloud or LLM in the intervention path. The reasoning is in [ADR 0001](decisions/0001-native-kotlin-modular-monolith.md) and [ADR 0002](decisions/0002-local-first-no-backend.md).

## The one rule that shapes everything

**Nothing plays unless the coordinator, having asked the safety gate, decides it should.**

```mermaid
flowchart TD
    S[Sensors / wearable] --> B[SignalBus]
    B --> D[Detection: AnomalyScorer]
    D -->|TriggerCandidate| C[InterventionCoordinator]
    U[UI / Tile / Notification / Watch] -->|InterventionEvent| C
    C -->|InterventionRequest| G[SafetyGate]
    G -->|Allow / Block| C
    C --> A[GroundingPlayer]
    C --> H[HapticPlayer]
    C -->|StateFlow&lt;InterventionState&gt;| U
    R[AudioRouteSource] --> G
    R -->|RouteLost| C
```

- **The detector never starts playback.** It emits a `TriggerCandidate`, and that's all it can do.
- **The coordinator is the single source of truth.** It serializes every `InterventionEvent` through the state machine in architecture spec §9, and exposes `StateFlow<InterventionState>`.
- **UI observes and never owns.** The activity, notification, Quick Settings tile and watch all render coordinator state and send events. Activity recreation must not affect a session.
- **Stop and route loss win.** They pre-empt any pending playback command.
- **Cooldown applies to automatic offers only.** Manual start is always available.

## Layers

| Layer | Modules | Android SDK? | Holds |
|---|---|---|---|
| Model | `core:model` | No | Plain data types shared everywhere |
| Domain / engine logic | `core:common`, `engine:detection`, `engine:calibration`, `engine:intervention`, `engine:safety` | **No** | State machine, scoring, safety rules, and the **contracts** (interfaces) platform code implements |
| Platform adapters | `engine:sensors`, `engine:audio`, `engine:haptics`, `core:database`, `core:preferences` | Yes | Implementations of domain contracts on top of Android APIs |
| Presentation | `core:designsystem`, `feature:*` | Yes | Compose UI and ViewModels |
| Composition root | `app` | Yes | Hilt wiring, Application, Activity, services, manifest |

### Dependency direction

Platform adapters depend on domain contracts, **never the reverse**. A contract belongs to the pure module that *consumes* it:

| Contract | Defined in | Implemented in |
|---|---|---|
| `SignalBus` | `engine:detection` | `app` (or `engine:sensors`) |
| `AudioRouteSource` | `engine:safety` | `engine:audio` (`AndroidAudioRouteMonitor`) |
| `GroundingPlayer` | `engine:intervention` | `engine:audio` (`Media3GroundingPlayer`) |
| `HapticPlayer` | `engine:intervention` | `engine:haptics` (`VibratorHapticPlayer`) |
| `MonotonicClock` | `core:common` | `app` (`SystemClock.elapsedRealtime`) |

Pure modules carry **no DI annotations**. `app/di/EngineModule.kt` is the only place they're bound to implementations. That keeps them trivially testable and keeps Hilt out of the domain.

## Process and lifecycle

| Component | Lives in | Responsibility |
|---|---|---|
| `MainActivity` | `app` | Compose UI host only |
| `GroundingPlaybackService` | `app/service` | Authorized playback; Media3 session; foreground `mediaPlayback` |
| `GroundingTileService` | `app/service` | Quick Settings manual start |
| `InterventionCoordinator` | `engine:intervention` | Serialized session events (singleton) |
| `AndroidAudioRouteMonitor` | `engine:audio` | Route changes |
| `GuardianService` | not yet declared | Monitoring; blocked on FGS type and Play policy ([roadmap](roadmap.md)) |
| `MaintenanceWorker` | not yet created | Cleanup and baseline maintenance (WorkManager) |
| `WearListenerService` | `wearable` / `app`, phase 5 | Watch communication |

Android services live in `app` because they wire several engine modules together. If one grows real logic, move the logic into an engine module and keep the service as a thin shell.

Never use silent tracks, fake media sessions, continuous WorkManager polling or restart loops to stay alive. If the OS kills monitoring, report it as inactive. Never auto-resume an interrupted session without user authorization.

## Time

- **Monotonic time** (`MonotonicClock`) is for every window, timeout and cooldown.
- **Wall-clock time** is only for user-facing history (`*EpochMs` fields).

Field names say which: `timestampMs` / `untilMs` are monotonic, and `*AtEpochMs` is wall-clock.

## Audio

These levels come from architecture spec §7. Ship level 1 and pre-rendered level 2 first.

1. Stereo anchoring: panning, centered narration, fades.
2. Binaural HRTF, **pre-rendered** into bundled assets. Don't also enable OEM spatialization on these, which would spatialize twice.
3. Head tracking is experimental.

Real-time DSP (C++/Oboe) is deferred until spatialization has shown value ([ADR 0005](decisions/0005-prerendered-binaural-audio.md)).
