# 0005. Pre-render binaural audio and play it with Media3 before building native DSP

- **Status:** Accepted
- **Date:** 2026-12-12

## Context

Android `Spatializer` depends on device capability and isn't a general sound-object renderer. The clinical value of spatial movement is itself unproven (architecture spec §7, §16).

## Decision

Ship stereo anchoring (level 1) and pre-rendered binaural assets (level 2) through Media3/ExoPlayer. Defer C++/Oboe real-time rendering and head tracking until a stationary-stereo vs. moving-spatial comparison shows value.

## Consequences

- Fast startup and predictable sound on every device.
- Positions and timing are fixed per asset; changing them means re-rendering.
- Never apply OEM spatialization on top of pre-rendered binaural content.
