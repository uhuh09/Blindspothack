# ANCHOR — Android Adaptive Grounding System

**Product specification and technical architecture · v0.1**

Working name: ANCHOR. Status: proposed architecture, not a clinically validated product.

## 1. Product vision

An offline-first, eyes-free grounding companion for people experiencing depersonalization, derealization (DPDR), dissociation, and emotional disconnection. The central product insight is removing executive initiation as a prerequisite for receiving support. The long-term goal is a closed-loop assistive system, rather than another guided meditation app.

Grounding and spatial audio are not established treatments for every dissociative experience. Automated detection, spatial orientation mechanisms, and the proposed protocol require validation. Sensor anomalies are not diagnoses.

### Design principles

- Zero cognitive friction: one-action manual grounding.
- Eyes-free operation, with no required screen attention during sessions.
- Ambient intelligence that offers support without claiming to detect a disorder.
- Personal adaptation based on explicit feedback.
- Local-first privacy and minimal retention.
- Immediate stop, dismissal, and consent withdrawal.
- Predictable, low-stimulation sound and visual design.

## 2. Product experience

| Mode | Function |
|---|---|
| Manual grounding | Start from the app, Quick Settings, notification, or watch shortcut. |
| Guardian | Opt-in monitoring and discreet offers of support. |
| Ambient anchor | User-controlled, low-intensity environmental audio. |
| Silent grounding | Predictable haptics when audio is unavailable or unwanted. |
| Personal calibration | Learn preferences, helpfulness, and self-reported trigger relevance. |

The app should avoid streaks, alarming notifications, and excessive symptom tracking.

## 3. Architecture decision

**Native Kotlin, modular monolith, local-first, event-driven architecture with unidirectional data flow.** Avoid Flutter/React Native for this platform-intensive implementation, and avoid cloud or LLM dependencies in the intervention path.

| Component | Selected technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, customized Material 3 |
| Architecture | Clean Architecture, MVI-style state |
| Dependency injection | Hilt |
| Concurrency | Coroutines, Flow, StateFlow |
| Database | Room |
| Preferences | DataStore |
| Encryption | Android Keystore-backed keys and encrypted storage |
| Audio MVP | Media3 / ExoPlayer, bundled stereo and binaural assets |
| Advanced DSP | C++ / Oboe, later |
| Background operation | Eligible foreground services |
| Deferred maintenance | WorkManager |
| Motion | SensorManager |
| Wearables | Wear OS Health Services and Data Layer |
| Historical biometrics | Health Connect |
| Optional future ML | LiteRT |
| Minimum OS | Android 10 / API 29, provisional |
| Backend | None for MVP |

## 4. System architecture

```mermaid
flowchart TD
    A[Phone sensors] --> D[Signal acquisition and normalization]
    B[Optional wearable] --> D
    D --> E[Feature extraction and personal baseline]
    E --> F[Intervention decision engine]
    C[Manual user input] --> G[Safety and consent gate]
    F --> G
    G --> H[Audio engine]
    G --> I[Haptic engine]
    H --> J[Feedback and local storage]
    I --> J
    J --> E
    G --> K[Suppress or offer support]
```

The detector never directly initiates playback. Every intervention passes through independent safety and consent checks. The UI observes the engine rather than owning it; activity recreation must not interrupt a session.

## 5. Android project structure

```text
anchor/
├── app/
├── core/
│   ├── model/
│   ├── common/
│   ├── database/
│   ├── preferences/
│   └── designsystem/
├── engine/
│   ├── sensors/
│   ├── detection/
│   ├── calibration/
│   ├── intervention/
│   ├── safety/
│   ├── audio/
│   └── haptics/
├── feature/
│   ├── onboarding/
│   ├── home/
│   ├── grounding/
│   ├── guardian/
│   ├── insights/
│   ├── settings/
│   └── support/
├── wearable/
├── benchmark/
└── testing/
```

Keep detection, calibration, and intervention logic pure Kotlin wherever possible, behind small interfaces, so sensor streams can be replayed in unit tests without an emulator. Platform adapters depend on domain contracts rather than the reverse.

## 6. Detection engine

### 6.1 Signal feasibility

| Signal | Implementation | Decision |
|---|---|---|
| Stillness | Accelerometer | Include |
| Micro-movement | Gyroscope | Include |
| Screen state | PowerManager / system events | Include |
| App switching | UsageStatsManager, special user-granted access | Optional |
| Time of day | Local timestamps | Include |
| Headphone connection | AudioManager | Include |
| Self-report | User feedback | Include |
| Global scrolling velocity | Restricted cross-app access | Defer |
| Global typing cadence | Custom IME or restricted access | Exclude |
| Heart rate | Wear OS Health Services | Phase 2 |
| HRV | Compatible wearable data | Experimental |
| Earbud respiration / head motion | Vendor-specific access | Research |

Do not require accessibility services, a custom keyboard, microphone access, or location tracking. Usage statistics do not provide unrestricted global touch events. Stillness and physiological changes are nonspecific and must not be treated as diagnostic evidence.

### 6.2 Acquisition

```kotlin
data class SignalEvent(
    val type: SignalType,
    val timestampMs: Long,
    val values: List<Float>,
    val quality: Float,
    val source: SignalSource
)

enum class SignalType {
    ACCELEROMETER, GYROSCOPE, SCREEN_STATE,
    APP_TRANSITION, HEART_RATE, HRV,
    HEADPHONE_STATE, USER_REPORT
}
```

A unified SignalBus distributes normalized events. Raw readings remain in bounded, short-lived memory buffers. Retain only necessary derived features. Use monotonic elapsed time for windowing and cooldowns.

### 6.3 Temporal features

| Window | Purpose |
|---|---|
| 5 seconds | Immediate movement and quality |
| 30 seconds | Activity changes |
| 120 seconds | Sustained stillness and transitions |
| 10 minutes | Contextual patterns |
| 7–14 days | Personal baseline |

Candidate features include motion variance, orientation stability, screen-active duration, transition frequency, and heart-rate deviation. Windows are provisional engineering defaults, not validated clinical thresholds.

### 6.4 Explainable anomaly scoring

Start with a weighted anomaly model rather than a neural network:

$$S_t = \\frac{\\sum_i w_i q_i f_i}{\\sum_i w_i q_i}$$

- `f_i`: normalized deviation from personal baseline.
- `w_i`: feature weight.
- `q_i`: quality and freshness.
- `S_t`: anomaly score, not probability of dissociation.

Missing data contributes no positive evidence. If coverage or denominator is inadequate, abstain. Initial illustrative weights: motion 0.35, screen 0.20, transitions 0.15, wearable 0.30. Normalize available weights only after minimum coverage requirements pass. Illustrative thresholds on a 0–100 scale: below 45 observe; 45–74 consider discreet check-in; 75 or higher consider offering grounding. Never treat these as validated thresholds.

### 6.5 Personal calibration

Begin with observation-only monitoring for approximately one week, subject to sufficient data. Learn robust medians and median absolute deviations. Evaluate detection relevance and intervention benefit separately.

| Feedback | Interpretation |
|---|---|
| I needed this | Possible relevant trigger |
| This helped | Positive outcome |
| I didn't need this | Reported false positive |
| This made things worse | Adverse outcome; reduce or disable profile |
| Not now | Contextually inconvenient |
| No response | Unknown |

## 7. Spatial audio engine

Android Spatializer is capability-dependent and is not a universal programmable sound-object renderer.

| Level | Implementation |
|---|---|
| 1 — Stereo anchoring | Smooth left/right panning, centered narration, controlled fades. |
| 2 — Binaural HRTF | Pre-rendered or real-time directional cues without relying on OEM spatialization. |
| 3 — Head tracking | Optional compatible hardware; experimental. |

Ship levels 1 and pre-rendered 2 first. Defer native DSP until spatialization has demonstrated value.

```mermaid
flowchart TD
    A[Ambient bed] --> D[Spatial renderer]
    B[Organic sound cues] --> D
    C[Recorded narration] --> D
    D --> E[Mixing, gain, fades, limiter]
    E --> F[Route and audio-focus safety]
    F --> G[Approved headphone output]
```

Use professionally recorded, bundled narration. MVP layers may be mixed offline into assets; later Oboe rendering enables independent gain, position, and timing. Avoid double spatialization when using pre-rendered binaural content. Smooth, predictable source arcs between -90 and +90 degrees are an initial experimental design; virtual distance and elevation are optional later controls.

## 8. Adaptive grounding protocol

Implement as a configurable state machine rather than a mandatory fixed recording.

| Phase | Time | Content |
|---|---|---|
| Arrival | 0:00–0:45 | Gentle fade-in, familiar sound, optional rhythmic pulse. |
| Spatial orientation | 0:45–2:00 | Predictable moving sounds, attention to external audio. |
| Sensory grounding | 2:00–4:00 | Optional prompts for touch, temperature, and surroundings. |
| Reorientation | 4:00–5:00 | Fade out, optional outcome check. |

Example prompts, subject to clinician and user review: notice the surface supporting you; notice the temperature of the air; listen for a real sound nearby; if comfortable, gently press your feet against the floor or touch thumb and finger together. Do not require eyes closed or breath synchronization. The original 0.1 Hz pulse is an optional audio characteristic, not a proven therapeutic mechanism.

| Profile | Duration | Characteristics |
|---|---|---|
| Quick anchor | 60 seconds | External sensory orientation |
| Standard | 5 minutes | Four-phase protocol |
| Gentle | 5 minutes | Stationary sounds, slower transitions |
| Voice-free | 3 minutes | Ambient tones only |
| External focus | 3 minutes | Environmental prompts, no breath focus |
| Silent | 1–2 minutes | Haptic patterns |
| Ambient | User-controlled | Neutral continuous audio |

Never autonomously increase sensory intensity because an anomaly score rises.

## 9. Intervention state machine

```mermaid
stateDiagram-v2
    [*] --> Idle
    Idle --> Monitoring: consented monitoring
    Idle --> Evaluating: manual start
    Monitoring --> Evaluating: candidate or manual start
    Evaluating --> Offered: eligible automatic candidate
    Evaluating --> Active: eligible manual start
    Evaluating --> Cooldown: suppress automatic candidate
    Offered --> Active: accept and recheck safety
    Offered --> Cooldown: dismiss or expire
    Active --> OutcomeCheck: complete or stop
    Active --> OutcomeCheck: route loss or interruption
    OutcomeCheck --> Cooldown: submit or skip
    Cooldown --> Monitoring: eligible and armed
    Cooldown --> Idle: monitoring disabled
    Cooldown --> Evaluating: manual start
```

```kotlin
sealed interface InterventionState {
    data object Idle : InterventionState
    data object Monitoring : InterventionState
    data object Evaluating : InterventionState
    data class Offered(val candidate: TriggerCandidate) : InterventionState
    data class Active(
        val sessionId: String,
        val profile: GroundingProfile,
        val phase: GroundingPhase
    ) : InterventionState
    data object OutcomeCheck : InterventionState
    data class Cooldown(val untilMs: Long) : InterventionState
}
```

Serialize events in a single coordinator. Notification, UI, watch, and playback state derive from the same source of truth. Stop and route-loss events take precedence over playback commands. Cooldown applies to automatic offers, not manual access.

## 10. Background services and lifecycle

| Component | Responsibility |
|---|---|
| MainActivity | Compose UI |
| GroundingPlaybackService | Active authorized playback; Media3 session |
| GuardianService | Eligible, explicitly enabled monitoring |
| GroundingTileService | Quick Settings entry |
| AudioRouteMonitor | Route changes |
| InterventionCoordinator | Serialized session events |
| MaintenanceWorker | Cleanup and baseline maintenance |
| WearListenerService | Optional watch communication |

Start Guardian with time-bounded, user-enabled sessions. Continuous monitoring and automatic background playback are contingent on Android version, service eligibility, permissions, and Play policy. Android 15 and later restrict audio focus and background execution; verify against the target SDK before shipping. Do not use silent tracks, fake media sessions, continuous WorkManager polling, or aggressive restart loops. Report monitoring as inactive if the OS terminates it. Do not automatically resume an interrupted session without appropriate user authorization.

## 11. Safety architecture

### Automation levels

1. **Manual only (default):** no automatic intervention.
2. **Gentle check-in:** discreet notification or optional haptic offer.
3. **Automatic ambient grounding (experimental):** previously consented low-intensity audio in an eligible armed session, only after validation.

No automatic full spoken interventions in the initial release.

### Audio routing

Verify intended and actual output where supported; observe route changes, handle headphone disconnection, and stop on unexpected transitions. Bluetooth connection alone does not establish privacy: car speakers and other outputs must not be treated as private headphones. Use silent grounding as an explicitly enabled alternative. Android routing races may permit momentary leakage; do not promise absolute headphone-only delivery across devices. Test on real hardware.

### Fail-safes

- Do not automatically interrupt calls, navigation, or existing audio.
- Suppress unsolicited interventions in uncertain contexts, including suspected driving.
- Never raise system media volume automatically; start at user-previewed gain.
- Always provide immediate stop controls.
- Proposed 30-minute automatic-offer cooldown and configurable daily limit.
- No-response is unknown, not recovery or emergency.
- Never automatically contact emergency services or trusted contacts from sensor inference.
- Provide offline-accessible support information, including US 988 and user-selected contacts.
- Stop monitoring when consent or required permission is withdrawn.

## 12. Wear OS companion

Offer standalone haptics and one-touch manual access. Health Services passive readings may be batched; do not assume real-time delivery. Health Connect is for historical data rather than real-time transport.

```mermaid
flowchart LR
    A[Wear OS Health Services] --> B[Watch feature extraction]
    B --> C[Wearable Data Layer]
    C --> D[Phone signal fusion]
    D --> E[Calibration and intervention]
    F[Watch tile] --> G[Standalone haptics]
    F --> C
```

Apple Watch and AirPods-specific capabilities are not dependencies.

## 13. Interface design

Three primary destinations: Anchor, Insights, Settings. Guardian configuration is accessible from Anchor or Settings.

- **Home:** large Ground me action, headphone status, Guardian state.
- **Active session:** minimal static visual anchor, current phase, always-visible End session action; encourage putting the phone down.
- **Guardian setup:** plain-language signal permissions and monitoring toggle.
- **Feedback:** More connected / About the same / Less comfortable / Not sure / Skip; separate trigger relevance question when appropriate.
- **Insights:** optional history and preferences, no diagnostic scores or streaks.

Use muted matte colors, organic forms, generous spacing, accessible contrast, TalkBack, large touch targets, and reduced motion. Avoid flickering, parallax, visual tunnels, and mandatory breathing animation.

## 14. Local data architecture

| Room entity | Purpose |
|---|---|
| GroundingSession | Timing, profile, initiation source |
| SessionFeedback | User-reported outcome and trigger relevance |
| TriggerCandidate | Proposed intervention and contributing features |
| FeatureWindow | Minimal derived monitoring statistics |
| PersonalBaseline | Rolling personal calibration |
| InterventionProfile | Audio and haptic configuration |
| ConsentRecord | Enabled signals and permissions |
| SafetyEvent | Blocked interventions and routing failures |

DataStore holds non-sensitive settings. Encrypt sensitive records using appropriate encrypted database or field storage with Keystore-backed keys; disable or explicitly exclude sensitive data from backups. Proposed retention: 30 days for derived monitoring features, short-lived raw buffers, user-controlled session history. Provide local deletion. No account, backend, API key, or mandatory subscription. Omit INTERNET permission if feasible; local diagnostics or explicitly user-exported reports only.

## 15. Development roadmap

| Phase | Scope | Gate |
|---|---|---|
| 1 | Grounding playback, state machine, safety, haptics, Quick Settings, Compose UI | Manual MVP |
| 2 | Preferences, feedback, profiles, encrypted local history | MVP expansion |
| 3 | Guardian observation, baseline, scoring, silent candidate logging | Research only |
| 4 | Opt-in check-ins, calibration, cooldowns, context suppression | Validation required |
| 5 | Wear OS, biometrics, independent watch haptics | Expansion |
| 6 | Oboe, HRTF convolution, dynamic objects, head tracking | Advanced research |

### Release criteria (proposed targets, not measured results)

| Metric | Target |
|---|---|
| Quick Settings manual start | One action once tile is installed, subject to OS restrictions |
| Bundled audio startup | Under 500 ms where hardware permits |
| Offline core functionality | All core features |
| Mandatory account | None |
| Raw typing or microphone collection | None |
| Stop control | Available throughout session |
| Unexpected speaker playback | Zero observed in test matrix; not a universal guarantee |
| Monitoring battery overhead | Below 3 percentage points over 8 hours versus matched baseline |
| Sensitive data network transmission | Zero |

Test Pixel, Samsung, and lower-cost phones; wired and Bluetooth headphones; car audio; screen-off behavior; process death; revoked permissions; incoming calls; battery saver; and route disconnections. Unit-test state transitions, stale/missing signals, consent gates, cooldowns and event races. Instrument playback and lifecycle integration; replay synthetic sensor streams to test detection without human exposure.

## 16. Clinical and product validation

Start with consented observation and self-reports before meaningful automation.

| Question | Measurement |
|---|---|
| Are offers timely and relevant? | Precision, recall where measurable, false prompts per day |
| Is grounding helpful? | Optional pre/post self-report and helpfulness |
| Does spatialization add value? | Matched content in stationary stereo versus moving spatial audio |
| Is the experience acceptable? | Adverse reactions, discomfort, increased detachment, interruptions |

A clinician experienced in dissociation should review scripts and research protocols. Seek appropriate ethics review for human-subject research. Verify Google Play health disclosures, foreground service requirements, and applicable regulatory obligations; a wellness label is not an exemption.

## 17. Final decisions and unresolved risks

**Selected:** native Android/Kotlin, Compose, modular event-driven monolith, no backend, explainable anomaly scoring, deterministic intervention state machine, Media3 with pre-rendered binaural assets, optional Wear OS, local-first privacy, independent safety gate, and manual-first release.

**Start implementation with:** GroundingPlaybackService, InterventionCoordinator, AudioRouteMonitor / safety controller, and GroundingTileService. These establish a useful standalone application without depending on unvalidated detection.

**Unresolved:** reliable passive detection, background execution eligibility, private routing guarantees, clinical value of spatial audio, and real-device battery performance.

**Provisional decisions:** working name, visual direction, minimum OS, feature weights, thresholds, time windows, cooldowns, retention, and staged scope. Revisit based on implementation tests, user research, and clinical input.

## Reference notes

Based on the supplied *Closed-Loop Spatial Audio Grounding System for Acute Dissociation & DPDR* concept and the expanded architecture discussion. Interactive chat illustrations are represented here as static specifications and Mermaid diagrams. API behavior and policy requirements must be checked before implementation against official documentation:

- [Android audio focus](https://developer.android.com/media/optimize/audio-focus)
- [Android spatial audio](https://developer.android.com/media/grow/spatial-audio)
- [Media3 background playback](https://developer.android.com/media/media3/session/background-playback)
- [Foreground service types](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [UsageStatsManager](https://developer.android.com/reference/android/app/usage/UsageStatsManager)
- [Wear OS Health Services](https://developer.android.com/health-and-fitness/health-services)
- [Health Connect](https://developer.android.com/health-and-fitness/guides/health-connect)
- [Google Play health apps policy](https://support.google.com/googleplay/android-developer/answer/14738291)

These documentation links are reference starting points, not a claim that all current platform or policy requirements were independently reverified for this Markdown export.
