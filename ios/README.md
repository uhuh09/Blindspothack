# Cove for iPhone, iPad and Apple Watch

Cove puts one short, prepared grounding exercise behind a single large control. The intended user is someone who sometimes feels detached or unreal and can choose to start an exercise, but finds it hard to read instructions or decide what to do in that moment.

[Watch the paired simulator demo](Evidence/Cove-Demo.mp4)

[Read the evidence brief](Evidence/Cove-Evidence.docx)

[Reproduce the timing tests](Evidence/README.md)

## Try it in Xcode

Open **Cove.xcodeproj** in Xcode, select **Cove** and an iPhone or iPad simulator, then press ⌘R. The minimum deployment target is iOS 17. All required resources are in this checkout. There are no Swift package downloads, accounts or API keys.

Build the **CoveWatch** scheme for the paired Watch simulator (watchOS 10 or newer). The iPhone target embeds the companion. On real devices choose the same signing team for both targets. If the bundle identifiers change, update the companion identifier in Info/Wrist.plist and preserve the .watchkitapp suffix on the Watch. Use a physical phone with a confirmed headset to test the voice. It stays off on the simulator's speaker route.

## Starting without keeping Cove open

- No arming step is needed. Tap the sun or use **Start a Cove session** in Shortcuts. A 90-second exercise is ready on first launch. Other lengths and settings are optional.
- **Play Cove chimes** is the audio-only Siri and Shortcuts action. **End Cove session** stops a running session. Assign the play action to a supported Action button or choose a safe time or Focus in a personal automation. Cove has no automatic schedule by default. A separate optional daily local notification waits for a tap. See **Watch & quick start** below the sun on iPhone or **Quick start** on iPad.
- The phone plays a single finite audio track at the selected level. It uses the playback audio category, so chimes can sound even if the phone's ringer is muted. Check the route and volume first. Use the phone’s media controls to pause. Switching apps or locking the phone is supported for audio. Taps and silent text pause in the background. An interruption or output loss pauses the audio.
- Open Cove on the Watch and choose **Start both** to request the phone session. A foreground Watch can initiate a session with Cove in the background on the phone. Starting on the phone cannot open a closed Watch app. Open it during playback to join the remaining cues. Keep it frontmost for wrist-down operation. The OS can end extended runtime. The Watch controls pause, resume, repeat, next and end.
- **Wrist only** runs a self-contained 30-second haptic exercise. With no connection, a stop ends wrist taps locally. Check the phone separately. The last received schedule can continue on either device during a disconnect. Long delays can miss a cue, and commands older than four seconds expire. No clinical monitoring or automatic episode detection is involved.
- For measured results, limitations and commands to reproduce the timing study, see [Evidence](Evidence/README.md).

## What the person does

1. **Optional setup.** While comfortable, choose 30, 90 or 180 seconds. Choose spatial chimes, centered chimes, taps on iPhone or silent text. In Settings, choose hands, feet or color for the second cue. Test the sound at low volume. A confirmation is required to enable speech on the current output.
2. **Start.** Tap the sun. The app also exposes **Start a Cove session** to Shortcuts. On a compatible phone the user can assign a shortcut to the Action button. There is no required check-in, login or menu after starting.
3. **Listen.** Chimes arrive from the left, right and center. The only task is noticing them. There is no correct response and no score.
4. **Notice a physical detail.** The sound becomes centered and more sparse. A prompt suggests noticing a texture, the support beneath the feet, or a color in the room. The hands and feet cues work with the spoken guide while looking away.
5. **Listen outside the app.** A final soft tone fades, leaving quiet to notice a sound in the room. The closing cue ends the exercise. Pause, repeat, skip, use silence or end whenever needed.
6. **Leave or reflect.** Optional feedback changes the closing text, then disappears when the user returns home. There is no inferred success, episode log or personalized medical recommendation.

## What this can change

An exercise library requires searching and choosing in the moment. A preselected sequence removes those tasks. For a person who wants to ground, a clear sound supplies a place to begin, and the silence that follows gives the user time to attend to their own environment. Direction is optional. A person who dislikes changing sound can choose the centered or silent version.

[Mind describes noticing sounds as a grounding technique](https://www.mind.org.uk/information-support/types-of-mental-health-problems/dissociation-and-dissociative-disorders/how-to-cope-with-dissociation/). This supports the design rationale. It does not establish that spatial sound improves DPDR or that Cove shortens an episode. A [review of DPDR treatment research](https://pubmed.ncbi.nlm.nih.gov/37431255/) describes the limited clinical evidence. The durations and sequence are prototype design decisions.

Cove cannot tell when an episode starts or when a person has recovered. In [one PTSD study](https://pubmed.ncbi.nlm.nih.gov/39798482/), heart rate varied considerably during dissociation. We left out physiological prediction, typing and scrolling surveillance. No data about other apps, movement or the microphone is collected. No medical claims or emergency services are provided. Use only when it is safe to shift attention and stop if uncomfortable. Seek professional support for distressing or recurring symptoms.

## Blind Spot demo

The 2015 [Guardian report on depersonalisation](https://www.theguardian.com/society/2015/sep/04/depersonalisation-disorder-the-condition-youve-never-heard-of-that-affects-millions) gives the historical context. The specific product question is whether a person can reach their preferred exercise even when navigating a screen feels difficult.

Show the 30-second option and choose a cue in advance. Start from the sun. Point out the three directions, the chosen prompt and the quiet interval. Show that moving audio can be switched off, and that disconnecting the headset should pause playback. Never simulate an episode as proof of effectiveness.

A useful next test compares time and taps to start, time to stop, screen glances, and reported comfort against a conventional exercise menu. Invite opt-in feedback while people are comfortable. Do not try to induce symptoms. Compare spatial with centered audio to test whether direction adds value. Clinical benefit would require appropriate independent evaluation.

## Implementation and testing

- SwiftUI, App Intents, local notifications, MediaPlayer and Watch Connectivity support the access paths. Shared/CuePlan.swift sets the chime onsets and the wrist uses the same schedule. The phone ties a monotonic clock to an absolute start date. The Watch uses the shared date and performs its own 40 ms polling. Acknowledgements and the latest context are versioned. The phone can also tap while Cove is visible.
- The paired tests checked the actual AVAudioPlayer playhead and requests to WatchKit. The iOS test runner warned about synchronous audio-session operations on the main thread. Measure activation latency on hardware before a pilot. Bluetooth latency, actual haptics, wrist-down behavior, physical lock-screen controls, Siri, automations and notification delivery still need device testing.
- Swift generates stereo chimes locally. For a directional sound, the opposite ear gets a quieter copy delayed by 10 samples at 24 kHz. Centered chimes have identical channels. AVAudioPlayer plays these recordings without head tracking.
- Speech is prerecorded locally. It requires a single supported headphone or Bluetooth route and user confirmation. Bluetooth can be a speaker, so users must identify their headphones. Changing the output revokes consent. The app requests interruption on disconnect, checks the route before each spoken cue and listens for route changes. Physical routing and disconnection latency need hardware testing.
- Settings persist locally. The voice permission is in memory only. The app has no backend. The external guidance link opens only on request.
- Press ⌘U to run the simulator tests. The tests exercise audio rendering, recording integrity, route restrictions, session controls and interruption handling. Also test real wired and Bluetooth headphones, app switching, device lock and Shortcuts on a phone before any public pilot.
- Tools includes scripts for the simulations and for regenerating the original landscape, icon and recordings. Only the generated resources ship in the app.

## AI disclosure

OpenAI Codex helped design and implement the prototype, research the rationale and comparable products, generate procedural artwork, run checks, compose the simulator video with FFmpeg and draft the evidence brief and this guide. The synthesized voice clips were generated locally with [Kokoro ONNX](https://github.com/thewh1teagle/kokoro-onnx) and the af_heart voice. No AI model runs during use. The early interaction study in Git history was retired when the app moved to native iOS.

## Adaptive devices

This branch also targets iPad, iPhone Duo and landscape orientations. Cove follows the live safe area and the current window size so that the same session can move between a compact window and a two-pane layout. Short windows can scroll. Taps offers foreground haptic cues without sound on supported devices. Silent retains text prompts. See the repository root for the corresponding Android build and device checks.
