# Cove

[Watch the current demos](docs/demos/README.md) · [iPhone Lock Screen guide](docs/demos/iPhone-Lock-Guide.mp4) · [Apple Watch Start and Stop](docs/demos/Watch-Start-Stop.mp4) · [Medical & spatial audio research](docs/research/dpdr-spatial-audio-neuroscience.md) · [Open-access paper archive](docs/research/papers/README.md)

Cove is an offline, local-first grounding app for iPhone, iPad, Apple Watch, and Android, designed for moments of acute detachment or derealization when reading menus or making multi-step decisions feels difficult. One tap starts a saved finite exercise (30, 90, or 180 seconds): pre-rendered MIT KEMAR binaural chimes move cleanly from side to center, settle into an optional physical or visual anchor, and fade into silence so attention returns to the real room around you.

[Cove features for the video](Cove%20Features.md) · [55-second demo script and shot list](docs/cove-demo-script.md) · [Headphone setup and audio checks](docs/acoustic-audio.md) · [Pulse check & limitations](docs/pulse-check.md) · [Device checks](docs/mobile-checks.md)

[iPhone home screen](docs/screens/cove-iphone-home.png) · [Android home screen](docs/screens/cove-android-home.png)

---

## Functional State of the App

Both native clients share the exact same three-section finite timing schedule ([CuePlan.swift](ios/Shared/CuePlan.swift) on Apple platforms, [CovePlan.kt](core/model/src/main/kotlin/com/example/grounding/core/model/CovePlan.kt) on Android):

1. **Spatial Orientation (First Third):** Acoustic harp and soft-mallet vibraphone cues alternate predictably across left ($-50^\circ$), right ($+50^\circ$), and center ($0^\circ$) in **Spatial** mode, or remain fixed at $0^\circ$ in **Centered** mode.
2. **Exteroceptive Anchor (Second Third):** Notes slow, soften (`0.60` gain), and center while optionally offering a prompt for **hands** (texture), **feet** (floor contact), or **color** (visual detail)—with no required breath-holding or closed eyes.
3. **External Room Listening (Final Third):** All instruments fade out, optionally prompting the listener to notice a sound in their physical environment (~4.3 seconds of silence before the closing cue).

### Implemented Capabilities by Platform

| Surface | Implemented Features | Build & Verification |
| :--- | :--- | :--- |
| **iPhone & iPad (`ios/Cove`)** | SwiftUI single-tap lakeside interface (`Start` / square `Stop`), 30 / 90 / 180 s durations, `Spatial` / `Centered` / `Taps` / `Silent` modes, per-output headphone confirmation for offline Kokoro voice prompts (`Audio.swift`), Home Screen widget (**Start Cove**), iOS 18+ Lock Screen & Control Center (**Play Cove**, **Stop Cove**), Siri/Shortcuts/Action button, adaptive iPad / iPhone Duo / landscape layouts, offline support list, private **Menu → Check in**. | Open [Cove.xcodeproj](ios/Cove.xcodeproj) (iOS/iPadOS 17+); 36 simulator unit/UI checks passed ([acoustic-audio.md](docs/acoustic-audio.md)). |
| **Apple Watch (`ios/Wrist`)** | Paired **With iPhone** playback controls (pause, resume, repeat, skip, stop), standalone **Wrist only** 30 s haptic exercise, private **Menu → Check in**, **Menu → Tap timer** (30 s or 1 min user-scheduled exercise), and **Menu → Pulse check** (opt-in resting vs. walking heart-rate comparison via HealthKit + Core Motion, strictly user-reviewed via **Review & end** with zero sensor-triggered prompts). | Build **CoveWatch** scheme in [Cove.xcodeproj](ios/Cove.xcodeproj) (watchOS 10+); Swift rule tests & Watch UI tests pass on simulator; physical Watch HealthKit/haptic verification pending. |
| **Android (`app`, `engine:*`, `feature:*`)** | Jetpack Compose fold-aware / adaptive UI, Media3/ExoPlayer playback of the 12 encoded 24 kHz AAC tracks + 6 Kokoro clips with `SPATIALIZATION_BEHAVIOR_NEVER`, strict private-route gating (`AudioRouteClassifier`), Home Screen widget, Quick Settings **Start Cove** / **Stop Cove** tiles, optional locked-playback vibration, and debug **Signal replay**. | Open root in Android Studio (JDK 17, Android SDK 35, API 29+); unit, instrumented, and muted-emulator tests verified ([mobile-checks.md](docs/mobile-checks.md)). |
| **Audio Pipeline (`tools/`)** | Deterministic offline renderer ([render-acoustic-cues.py](tools/render-acoustic-cues.py)) retuning 7 CC0 VCSL harp/vibraphone recordings (`220–392 Hz`), convolving them with Bill Gardner & Keith Martin's 1994 **MIT KEMAR** HRIRs (`elev0/H0e000a.wav`, `H0e050a.wav`), and exporting byte-reproducible Android AAC mixes ([render-android-cues.sh](tools/render-android-cues.sh), [check-acoustic-cues.py](tools/check-acoustic-cues.py)). | All 13 iOS WAVs and 12 Android AAC mixes verified byte-for-byte with SHA-256 source checksums. |

> **Scope & Safety Boundaries:** Cove is 100% offline—no account, backend, microphone, or saved symptom history. Voice confirmation clears on app restart or output change. Android background monitoring (`engine:detection` / `wearable:`) remains inactive outside debug `Signal replay`, and Watch sensor-initiated alerts were explicitly retired after synthetic counterexample testing ([pulse-check.md](docs/pulse-check.md)). Cove is not a medical diagnostic or treatment device, and clinical efficacy has not been evaluated.

---

## Medical & Neuroscientific Research Rationale

A full technical synthesis—including 60+ peer-reviewed citations and 8 archived open-access PDFs—is documented in [dpdr-spatial-audio-neuroscience.md](docs/research/dpdr-spatial-audio-neuroscience.md) and [docs/research/papers/](docs/research/papers/README.md).

### 1. Pathophysiology of DPDR & Dissociation
* **Corticolimbic Disconnection & Overmodulation:** Functional neuroimaging shows hyperactive **vlPFC/mPFC** suppressing the **amygdala**, **anterior insular cortex (AIC)**, and **periaqueductal gray (PAG)**—producing emotional numbing and detachment (**Sierra & Berrios, 1998**; **Phillips et al., 2001**; **Lemche et al., 2007, 2008**; **Lanius et al., 2010**; [Medford et al., 2016](docs/research/papers/medford_2016_frontiers.pdf)), alongside Triple-Network (**DMN–CEN–SN**) reorganization (**Nicholson et al., 2020**; **Lebois et al., 2021**).
* **Interoceptive Predictive Coding & Vestibular–TPJ Disintegration:** Under active inference, conscious presence depends on **AIC** suppression of interoceptive prediction errors ([Seth et al., 2012](docs/research/papers/seth_2012_predictive_coding.pdf)), while **TPJ** and **PIVC** integrate vestibular/proprioceptive cues for self-location and body ownership (**Lopez & Blanke, 2011**; **Blanke, 2012**). DPDR patients show impaired cortical gating of **Heartbeat-Evoked Potentials (HEPs)** (**Schulz et al., 2015**; [Sedeño et al., 2014](docs/research/papers/sedeno_2014_interoception.pdf)), and vestibular mismatch directly induces DP/DR sensations (**Sang et al., 2006**; **Jáuregui-Renaud et al., 2008**).
* **Autonomic Paradox & Startle Latency:** DPDR exhibits electrodermal/cardiovascular blunting to emotional stimuli ([Michal et al., 2013](docs/research/papers/michal_2013_autonomic.pdf); [Owens et al., 2015](docs/research/papers/owens_2015_cardiovascular.pdf)) **paired with shortened latency to acoustic startle** (**Sierra et al., 2002**), while real-world ambulatory heart rate varies too widely across activities to serve as an automatic episode detector (**[pulse-check.md](docs/pulse-check.md)**).

### 2. How Cove's Acoustic Cues Map to Neural Circuits

| Cove Design Choice | Psychoacoustic & Neurobiological Mechanism | Key Literature |
| :--- | :--- | :--- |
| **MIT KEMAR HRTF Cues (not binaural beats)** | Preserves ITD, ILD, and pinna spectral notches to externalize sound in 3D space rather than creating in-head dichotic beats (whose EEG entrainment evidence is inconsistent). Android sets `SPATIALIZATION_BEHAVIOR_NEVER` to prevent double-spatialization. | Middlebrooks & Green (1991); Hartmann & Wittenberg (1996); Ingendoh et al. (2023); [ADR 0005](docs/decisions/0005-prerendered-binaural-audio.md) |
| **$\pm 50^\circ \leftrightarrow 0^\circ$ Lateral Arcs** | Engages the **posterodorsal auditory "where/how" stream** (planum temporale, pSTG, IPL/IPS—activating ~30 ms earlier than ventral stream) converging with vestibular frames in **TPJ/PIVC**, stabilizing contracted **Peripersonal Space (PPS)** in dissociative states. | Rauschecker & Tian (2000); Ahveninen et al. (2006); [Canzoneri et al. (2012)](docs/research/papers/canzoneri_2012_pps_audio.pdf); [Serino et al. (2015)](docs/research/papers/serino_2015_pps.pdf); Rabellino et al. (2020) |
| **22 ms Raised-Cosine Onset & Gain Caps** | Avoids abrupt acoustic rise times and high-frequency transients that trigger brainstem startle in trauma/DPDR cohorts with P50/PPI gating deficits and shortened startle latency. | Neylan et al. (1999); Sierra et al. (2002); Blumenthal et al. (2005); Pineles et al. (2016) |
| **Exteroceptive `hands`/`feet`/`color` + Room Silence** | Trains outward attentional shift (consistent with CBT-for-DPDR) while avoiding forced breath/inward focus that can trigger dysregulated arousal or dissociation in vulnerable listeners. | Hunter et al. (2003, 2005, 2025); Britton et al. (2021); Fani et al. (2023) |
| **Deferred Head-Tracking (Level 3)** | Dynamic head-tracked BRIRs raise headphone externalization from 20% to 65% and engage sensorimotor agency, but remain deferred until fixed **Spatial** vs. **Centered** trials prove clinical value. | Wallach (1940); [Brimijoin et al. (2013)](docs/research/papers/brimijoin_2013_externalization.pdf); [ADR 0005](docs/decisions/0005-prerendered-binaural-audio.md) |

---

## Try It & Quick Links

* **First Listen:** Put on stereo headphones at low volume, open **Menu → Sound mode → Spatial**, optionally confirm **Menu → Voice guide → These are my headphones**, and tap **Start**. Choose **Centered**, **Taps**, or **Silent** at any time; tap the center square to stop immediately.
* **Lock Screen & Quick Settings:** See [locked-playback.md](docs/locked-playback.md) for iOS 18+ **Play Cove** / **Stop Cove** and Android Quick Settings tiles (locked starts omit spoken prompts).
* **Platform Alignment:** Keep [CuePlan.swift](ios/Shared/CuePlan.swift) and [CovePlan.kt](core/model/src/main/kotlin/com/example/grounding/core/model/CovePlan.kt) synchronized and run `./tools/render-android-cues.sh` + `python3 tools/check-acoustic-cues.py` after score updates.

| If you want to… | Read |
| :--- | :--- |
| Read the DPDR medical & spatial audio research | [docs/research/dpdr-spatial-audio-neuroscience.md](docs/research/dpdr-spatial-audio-neuroscience.md) · [papers/](docs/research/papers/README.md) |
| Inspect acoustic rendering & verification | [docs/acoustic-audio.md](docs/acoustic-audio.md) |
| Review Watch pulse checks & tap timer | [docs/pulse-check.md](docs/pulse-check.md) |
| Run iOS & Android build/device checks | [docs/mobile-checks.md](docs/mobile-checks.md) · [ios/README.md](ios/README.md) |
| Understand architecture, safety & ADRs | [docs/architecture.md](docs/architecture.md) · [docs/safety-and-privacy.md](docs/safety-and-privacy.md) · [docs/decisions/](docs/decisions/) |

## Repository Layout

```text
ios/            SwiftUI iPhone/iPad/Watch app, CuePlan.swift, KEMAR cues, and tests
tools/          Python/FFmpeg KEMAR HRTF cue renderer and cross-platform audio checker
app/            Android composition root: MainActivity, Quick Settings tiles, services
core/           Shared Android models (CovePlan.kt), database, preferences, design system
engine/         Session engine: safety routing, Media3 player, haptics, inactive detection
feature/        Jetpack Compose screens and adaptive/foldable layouts
wearable/       Wear OS companion (inactive phase 5)
benchmark/      Android macrobenchmarks
testing/        Shared test fakes and synthetic signal streams
build-logic/    Gradle convention plugins (grounding.*)
docs/           Guides, ADRs, demos, device checks, and DPDR research + PDF archive
```
