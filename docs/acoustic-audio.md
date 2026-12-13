# Cove audio exercise

One tap starts the saved exercise. A few notes give the listener something to follow, then fade so they can hear their surroundings. The person can skip a cue or stop at any time.

## First listen

1. When it is comfortable to listen, put on stereo headphones and start at low volume. Choose **Menu → Session length → 30 seconds** for a short example. The default is 90 seconds.
2. Choose **Sound mode → Spatial**. Choose **Centered** for a fixed sound. If the movement feels uncomfortable, stop with the square button or choose **Menu → Use silence** during playback.
3. For words, select **Menu → Voice guide → These are my headphones** on a supported private connection. Choose hands, feet or a color in **Settings**. Return to the lake and tap **Start**. There is no direction to guess and no response to give.

Voice is optional and off by default. Confirm again after restarting Cove or changing the output. A new locked start plays notes without speech. Unguided notes can play over the phone speaker. Android blocks unverified Bluetooth outputs, so use supported wired headphones if the connection is unavailable. Silent and Taps have no audio.

## What you hear

| Time in the 30-second guided example | Exercise |
| --- | --- |
| 0 seconds | A brief invitation to follow one note. In Spatial, the first three notes come from left, right and center. |
| 10 seconds | One prompt about a texture, the surface under the feet or a nearby color. A softer centered note follows. |
| 20 seconds | Listen for a sound nearby or a moment of quiet. The instruments have already faded. The guide leaves about 4.3 seconds of quiet after this line. |
| 27.35 seconds | A short spoken close. The unguided version uses one centered closing note. |

The 90- and 180-second exercises follow the same three equal sections. Optional taps retain a marker at the start of the last section. Cove never turns on the microphone to check the room.

[Mind’s guidance on dissociation](https://www.mind.org.uk/information-support/types-of-mental-health-problems/dissociation-and-dissociative-disorders/how-to-cope-with-dissociation/) describes using sounds and textures for grounding. The timing, music and positions are design choices. A [review of grounding research](https://pmc.ncbi.nlm.nih.gov/articles/PMC13578657/) describes gaps in the evidence. Cove has not been clinically evaluated for treating dissociation or depersonalization/derealization disorder.

## Recordings and rendering

Seven [Versilian Community Sample Library](https://github.com/sgossner/VCSL/tree/c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e) recordings supply the plucked concert harp and soft mallet vibraphone. Versilian Studios and contributors released them under CC0. The renderer retunes each pair, aligns their attacks and fades the tails.

The renderer filters the same instrument through separate left and right ear measurements from Bill Gardner and Keith Martin’s [MIT KEMAR dataset](https://sound.media.mit.edu/resources/KEMAR.html), © 1994 MIT Media Laboratory. Each pair includes frequency, level and arrival-time differences. The center uses the front response. The side positions use the 50° diffuse-field equalized response and its mirror. These are fixed binaural positions with no head tracking or binaural beats. How distinct they sound depends on the listener and the playback setup.

iOS mixes 13 short stereo recordings into a finite track. Android ships the same 12 combinations of duration, position and guide timing as AAC. Both use 24 kHz stereo. The optional [Kokoro](https://huggingface.co/hexgrad/Kokoro-82M) voice was generated offline. The apps play each spoken file separately after checking the confirmed output. No model or asset download runs on the phone. Keep the [credits](../ios/Cove/Media/cove_audio_credits.txt) with distributed copies.

## Verification

Using the bundled audio, the following checks ran locally on the development builds.

- **iPhone** · The app built and launched. All 36 simulator tests passed, including the recorded note pairs, playback controls, prompt timing, output changes and missing recordings.
- **Android** · All 85 selected unit tests and 16 installed tests passed. A separate run on a muted emulator played both 30-second modes, paused, resumed, moved to each later section and stopped. The installed app could open and seek all 12 scores. Its decoder opened all six session prompts.
- **Audio** · All 13 original renders and 12 Android encodes reproduced byte for byte with the same tools. The [checker](../tools/check-acoustic-cues.py) compares the Swift mixes to decoded Android files. It checks the direction of each attack, room silence, all three anchor choices, and time for a prompt to start up to half a second late. The highest full-gain sample in the offline mixes was 0.378 on a scale of 0 to 1. Actual loudness depends on device volume and headphones.

Before a hardware demonstration, listen at a low level on the intended headphones. Compare Spatial and Centered with the same settings. Check comfort, speech clarity and the room pause. Stop mid-word, unplug during a note, swap headphones while paused and interrupt with a call. Verify that nothing restarts by itself and no speech transfers to the speaker. The software checks cannot verify those physical outcomes.

## Reproduce the audio checks

Building the apps uses the bundled media. The following developer commands run from the repository root on macOS with Xcode, FFmpeg and NumPy. The audio check used Python 3.12, NumPy 2.5.5 and FFmpeg 9.0. Encoder versions can change the bytes.

```sh
work="$(mktemp -d)"
COVE_PCM_DIR="$work/pcm" COVE_AUDIO_OUT="$work/android" ./tools/render-android-cues.sh
python3 tools/check-acoustic-cues.py "$work/pcm" --samples "$work/listen"
for file in "$work/android"/*.m4a "$work/android"/*.mp3; do
  cmp "$file" "engine/audio/src/main/res/raw/$(basename "$file")" || exit 1
done
cmp "$work/android/cove_audio_credits.txt" engine/audio/src/main/assets/cove_audio_credits.txt
```

The checker reads the Android files in the project. The commands compare a fresh export with those files and write four 30-second stereo listening copies. Guided examples include the hands prompt. They are offline mixes at the recorded level, independent of your app volume and headphone settings.

To rebuild the 13 notes separately, use the same temporary folder. Only the next command with `--fetch` downloads missing source recordings and measurements. The [renderer](../tools/render-acoustic-cues.py) verifies each SHA-256 digest. Omit the flag when using a populated cache.

```sh
python3 tools/render-acoustic-cues.py "$work/sources" --fetch --output "$work/notes"
for file in "$work/notes"/*.wav; do
  cmp "$file" "ios/Cove/Media/$(basename "$file")" || exit 1
done
```

To update the bundled audio intentionally, omit `--output` on the note renderer and run `./tools/render-android-cues.sh` without the output overrides. Recheck both packages after a change. The optional [voice generator](../ios/Tools/make_voice.py) overwrites the iOS MP3s. Run it before the Android export if changing any spoken words. The recorded build used Kokoro ONNX 0.6.1, ONNX Runtime 1.32.0, lameenc 1.9.0 and voice `af_heart` at speed 0.91.

```sh
python3 ios/Tools/make_voice.py /path/to/model.onnx /path/to/voices.bin
```

| Kokoro v1.0 input | SHA-256 |
| --- | --- |
| Int8 model | `6e742170d309016e5891a994e1ce1559c702a2ccd0075e67ef7157974f6406cb` |
| Voice bank | `bca610b8308e8d99f32e6fe4197e7ec01679264efed0cac9140fe9c29f1fbf7d` |

For app checks follow [mobile verification](mobile-checks.md). Use one virtual device at a time. For the five local test tasks in this audio pass, run the following command.

```sh
./gradlew --max-workers=2 :engine:intervention:test :engine:safety:test \
  :engine:audio:testDebugUnitTest :feature:home:testDebugUnitTest :app:testDebugUnitTest
```
