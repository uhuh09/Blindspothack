# Bundled Audio Assets

All bundled audio assets live under `src/main/res/raw/` and follow the naming convention in [docs/conventions.md](../../docs/conventions.md#audio-assets).

| File | Profile / Layer | Spatial Level | Source | License | Loudness Target | Clinical Review |
|---|---|---|---|---|---|---|
| `standard_ambient_bed_v1.ogg` | `STANDARD`, `QUICK`, `EXTERNAL_FOCUS` / ambient bed (stereo L/R gentle panning arc, 20 s loopable) | Level 1 (stereo anchoring, not pre-rendered binaural) | Synthesized placeholder via FFmpeg (48 kHz Ogg Opus, low-passed soft harmonic pad) | CC0 / project-owned | Provisional low-stimulation target (~-24 LUFS) | Placeholder only; narration and final sound design pending clinician review (see `docs/roadmap.md`) |
| `gentle_ambient_bed_v1.ogg` | `GENTLE` / stationary ambient bed (centered warm low-passed harmonic pad, no panning, 16 s loopable) | Level 1 (stationary stereo, not pre-rendered binaural) | Synthesized placeholder via FFmpeg (48 kHz Ogg Opus, 196 Hz + 293.66 Hz low-passed pad) | CC0 / project-owned | Provisional low-stimulation target (~-24 LUFS) | Placeholder only; pending clinician review |
| `voice_free_ambient_bed_v1.ogg` | `VOICE_FREE` / ambient tones only (gentle slow stereo modulation, 16 s loopable) | Level 1 (stereo anchoring, not pre-rendered binaural) | Synthesized placeholder via FFmpeg (48 kHz Ogg Opus, 220 Hz + 329.63 Hz low-passed tones) | CC0 / project-owned | Provisional low-stimulation target (~-24 LUFS) | Placeholder only; pending clinician review |
| `ambient_anchor_bed_v1.ogg` | `AMBIENT` / neutral continuous anchor (warm filtered pink-noise texture, centered, 16 s loopable) | Level 1 (stationary stereo, not pre-rendered binaural) | Synthesized placeholder via FFmpeg (48 kHz Ogg Opus, band-limited 60–450 Hz pink noise) | CC0 / project-owned | Provisional low-stimulation target (~-24 LUFS) | Placeholder only; pending clinician review |
