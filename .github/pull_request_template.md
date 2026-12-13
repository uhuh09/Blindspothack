## What and why

<!-- What changes, why, and the roadmap phase it belongs to. Link the issue/ADR. -->

## How it was tested

<!-- Unit tests, device testing (which devices/outputs), or why not tested. -->

## Safety checklist

<!-- Required if this touches engine/*, app/service, AndroidManifest.xml, core/database or user-facing copy. Otherwise delete. -->

- [ ] No path to playback or haptics bypasses `SafetyGate`
- [ ] Stop / route loss still pre-empts playback
- [ ] No new permission, network access or persisted raw data
- [ ] Failure paths resolve toward not playing / not automating
- [ ] Provisional values are labeled
- [ ] New user-facing copy is in `strings.xml` and flagged for clinical review if it's a prompt

## Notes for reviewers

<!-- Risks, follow-ups, anything surprising. -->
