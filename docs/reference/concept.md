# Closed-Loop Spatial Audio Grounding System for Acute Dissociation & DPDR

## 1. Clinical & Product Rationale

### Why Standard Apps Fail During Dissociation
Depersonalization-Derealization Disorder (DPDR) and acute trauma-induced dissociative episodes affect **1%–2%** of the population chronically and **10%+** episodically. When an episode occurs:
* **Executive Initiation Drops:** The user enters a dorsal-vagal "freeze" or hypoarousal state, making the multi-step process of unlocking a phone, finding an app, and selecting an exercise nearly impossible.
* **Screen-Induced Tunnel Vision:** Looking at a glowing, flat 2D screen reinforces visual derealization (the feeling that the world is flat, two-dimensional, or unreal).
* **Cognitive Overload:** Reading text instructions or making choices increases anxiety and detachment.

### Why Closed-Loop Spatial Audio Works
By passively detecting behavioral and physiological precursors on-device and automatically initiating **eyes-free 3D spatial audio**, the system bypasses the need for user initiation and visual focus. Auditory spatial cues stimulate the auditory cortex and vestibular/spatial orientation networks, pulling attention back into three-dimensional physical space.

---

## 2. Passive Detection Pipeline (Multi-Modal)

To avoid false-positive alarm fatigue, the detection engine uses a tiered confidence model combining phone-only behavioral signals with optional wearable biometrics.

### Tier 1: Phone-Only Signals (Zero Additional Hardware)
1. **Interaction Freeze After High-Velocity Scrolling:**
   * *Pattern:* Rapid, repetitive thumb scrolling (doomscrolling/numbing behavior) followed by an abrupt halt where the screen remains unlocked and active for 45–180 seconds with zero touch input and minimal micro-tilt movement.
2. **Erratic Typing & Cadence Collapse:**
   * *Pattern:* Sudden spike in backspace/deletion ratio (>40%) paired with erratic inter-keystroke intervals, often indicating cognitive fog or derealization mid-message.
3. **Circadian & Session Anomalies:**
   * *Pattern:* Prolonged daytime screen-on inactivity or late-night repetitive app-switching loops without meaningful interaction.

### Tier 2: Wearable & Earbud Signals (High-Precision Confirmation)
1. **Heart Rate / Motion Decoupling (Smartwatch):**
   * *Pattern:* Sudden drop or spike in heart rate variability (HRV) and elevated heart rate while the accelerometer registers complete physical stillness (classic freeze-response signature).
2. **In-Ear Micro-Motion & Respiration (AirPods / Smart Earbuds):**
   * *Pattern:* Loss of natural head micro-movements (staring blankly) paired with shallow, rapid thoracic breathing picked up by beamforming microphones.

### Trigger Confidence Scoring
* **Low Confidence (0.4–0.6):** Subtle ambient fade-in of low-frequency grounding audio (non-intrusive; easily ignored if false positive).
* **High Confidence (>0.75):** Full interactive spatial grounding sequence initiated (only if headphones/earbuds are connected).

---

## 3. Closed-Loop Audio Therapy Protocol

The intervention follows a **4-Phase Acoustic Anchoring Sequence** built using Head-Related Transfer Functions (HRTF) / binaural spatial audio APIs (e.g., Apple `AVAudioEngine` / `PHASE`, Android `Spatializer`).

### Phase 1: Gentle Entry & Entrainment (0:00 – 0:45)
* **Goal:** Avoid startling a dissociated user while gently capturing auditory attention.
* **Audio Design:** Warm, low-pass filtered brown noise (120 Hz – 400 Hz) fades in over 10 seconds, accompanied by a subtle sub-bass pulse oscillating at **0.1 Hz (6 cycles per minute)** to subconsciously entrain slow diaphragmatic breathing.

### Phase 2: Spatial Orientation & Bilateral Anchoring (0:45 – 2:00)
* **Goal:** Break 2D visual tunnel vision by mapping 3D physical space around the listener's head.
* **Audio Design:**
  * Soft, organic acoustic tones (e.g., muted marimba, rain droplets, or warm harmonic chimes) pan smoothly across azimuth angles ($-90^\circ$ left to $+90^\circ$ right) and slight elevation shifts.
  * Unlike harsh bilateral stimulation, movements follow slow, predictable parabolic arcs to restore a sense of physical dimension and bodily boundary.

### Phase 3: Eyes-Free 5-4-3-2-1 Somatic Grounding (2:00 – 4:00)
* **Goal:** Reconnect interoceptive and exteroceptive awareness without requiring the user to open their eyes or look at a screen.
* **Audio Design:**
  * A calm, low-register, non-urgent human voice positioned close to the center-front acoustic field (intimate proximity effect).
  * **Prompts (paced with 8–10 second pauses):**
    * *"Keep your eyes wherever they are. Feel the weight of your body pressing into whatever is beneath you."*
    * *"Notice the temperature of the air on your hands and face."*
    * *"Listen for one sound in the room outside these headphones... and one sound further away."*
    * *"Press your feet flat into the floor, or press your thumb and index finger gently together."*

### Phase 4: Re-Engagement & Exit Check (4:00 – 5:00)
* **Goal:** Verify return of executive control and log trigger accuracy.
* **Audio Design:**
  * Spatial tones gradually fade into neutral room tone.
  * Voice prompt: *"Whenever you feel ready, tap your earbud once—or tap the screen—to let me know you're back."*
  * **Feedback Loop:** A single tap logs the event as a confirmed helpful intervention; a double-tap or immediate dismissal flags the trigger as a false positive to recalibrate the user's personal detection threshold.

---

## 4. Technical Architecture & Safety Guardrails

### Audio Routing & Privacy Guardrail (Critical)
* **Headphone-Only Voice Delivery:** Spoken therapeutic prompts **must never** play through external phone speakers, which could cause acute social embarrassment or panic in public spaces.
* **Fallback Behavior:** If `AVAudioSession` / `AudioManager` detects built-in speakers instead of Bluetooth/wired headphones, the app suppresses audio and delivers a discreet, rhythmic low-amplitude haptic heartbeat pulse on the phone or smartwatch instead.

### On-Device Processing & Battery Optimization
* **100% Local Inference:** Keystroke cadence, accelerometer vectors, and audio features are processed strictly on-device via CoreML / TensorFlow Lite. No raw audio or keystroke text is ever recorded or transmitted.
* **Low-Power Sensor Batching:** Continuous monitoring relies on OS-batched motion coprocessor events and lightweight touch-session listeners rather than polling high-drain sensors continuously.

### Clinical Safety Boundaries
* **Non-Diagnostic Positioning:** Framed as a wellness and somatic grounding aid rather than a medical diagnostic tool.
* **Crisis Escalation:** If severe distress persists across consecutive interventions or user-triggered distress thresholds are exceeded, the UI surfaces one-tap access to local crisis lines (e.g., 988 in the US) and pre-designated trusted contacts.