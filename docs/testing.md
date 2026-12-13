# Testing

## Where tests go

| Kind | Location | Runs on | Use for |
|---|---|---|---|
| Unit (JVM) | `src/test` in pure modules | JVM | State machine, scoring, calibration, safety rules. **The bulk of the tests.** |
| Unit (Android lib) | `src/test` in Android modules | JVM | ViewModels, mappers, anything that doesn't touch Android APIs |
| Instrumented | `src/androidTest` | Device / emulator | Playback, services, route changes, Room migrations |
| Macrobenchmark | `:benchmark` | Physical device | Startup and, later, audio-start latency |

This is why logic lives in pure modules: if a test needs an emulator, first check whether the logic belongs in a pure module instead.

## Conventions

- JUnit 4, `kotlinx-coroutines-test`, Turbine for flows. Shared fakes and builders are in `:testing`, added as `testImplementation(project(":testing"))`.
- Test names use backticks and describe behavior: `` `abstains when coverage is below minimum` ``.
- Use `FakeMonotonicClock` for anything time-based, and never `Thread.sleep` or the real clock.
- Prefer fakes over mocking libraries. Add a mocking library only when a fake would be unreasonable, with a note in the PR.
- See `engine/detection/src/test/.../AnomalyScorerTest.kt` for the reference style.

## What must be covered

Architecture spec §15 lists these as required:

- **State machine:** every transition in §9, including invalid events in each state, stop/route-loss precedence, and event races.
- **Safety gate:** every `BlockReason`, consent withdrawal and missing permissions.
- **Cooldowns and limits:** automatic offers are blocked, and manual start is never blocked.
- **Detection:** stale and missing signals, low quality, abstain behavior.
- **Persistence:** Room migrations (with exported schemas) and data deletion.

## Synthetic sensor streams

Detection is tested by **replaying synthetic streams**, never by exposing people to it. Add builders to `SyntheticSignals` in `:testing`. Don't commit real recordings from anyone, including yourself.

## Device test matrix

The automated tests can't cover these, so run them by hand before any release that touches audio, services or routing (§15):

| Area | Cases |
|---|---|
| Devices | Pixel, Samsung, one lower-cost device |
| Output | Wired headphones, Bluetooth headphones, **car audio**, speaker, disconnect mid-session |
| Lifecycle | Screen off, process death, activity recreation, battery saver |
| Interruptions | Incoming call, navigation prompt, other media playing |
| Permissions | Revoked notification / sensor / usage access mid-session |

Record results in the release PR. "Unexpected speaker playback: zero observed in this matrix" is the target, and it isn't a guarantee.

## Release targets (proposed, not measured)

| Metric | Target |
|---|---|
| Quick Settings manual start | One action |
| Bundled audio startup | < 500 ms where hardware permits |
| Monitoring battery overhead | < 3 pp over 8 h vs. matched baseline |
| Sensitive data over network | Zero |
