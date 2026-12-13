"""Check the shipped AAC tracks against the Swift mixes and make optional offline listening copies."""
import argparse
import csv
import subprocess
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
APPLE = ROOT / "ios/Cove/Media"
ANDROID = ROOT / "engine/audio/src/main/res/raw"
RATE = 24_000


def check(ok, label):
    if not ok:
        raise ValueError(label)


def pcm(path):
    with wave.open(str(path), "rb") as source:
        check(source.getparams()[:3] == (2, 2, RATE), f"Unexpected format in {path}")
        raw = source.readframes(source.getnframes())
    return np.frombuffer(raw, "<i2").reshape(-1, 2).astype(np.float32) / 32768


def decode(path, channels):
    # No resampling or channel remix. Android instrumented tests also check the file headers.
    raw = subprocess.check_output(["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le", "-"])
    return np.frombuffer(raw, "<f4").reshape(-1, channels)


def peak(audio):
    return float(np.max(np.abs(audio)))


def similarity(x, y):
    def product(a, b):
        return float(np.sum(a * b, dtype=np.float64))
    return product(x, y) / (product(x, x) * product(y, y)) ** 0.5


def check_note(audio, event, label):
    at, hz, side = event
    start = round(float(at) * RATE)
    note = audio[start:start + RATE * 2 // 5]
    side = int(side)
    # Compare the attack with the intended recorded instrument, including its timbre.
    position = {-1: "left", 0: "center", 1: "right"}[side]
    ref = pcm(APPLE / f"cove_{hz}_{position}.wav")[:len(note)]
    check(similarity(note, ref) > 0.99, f"{label} wrong recording at {at}")
    if not side:
        check(peak(note[:, 0] - note[:, 1]) < 0.001, f"{label} off center at {at}")
        return
    # A level difference alone would also pass with simple panning. Check delay separately.
    near, far = note.T if side == -1 else note.T[::-1]
    ratio = 10 * np.log10(np.mean(near**2) / np.mean(far**2))
    delay = np.argmax([np.sum(near[:-24] * far[i:i + len(near) - 24]) for i in range(25)])
    check(2 < ratio < 6 and 11 <= delay <= 17, f"{label} ear response at {at}")


def guide_clips():
    clips = {}
    for name in ("chime", "hands", "feet", "color", "room", "finish"):
        source = APPLE / f"{name}.mp3"
        check(source.read_bytes() == (ANDROID / source.name).read_bytes(), f"{name} mismatch")
        clip = decode(source, 1)
        check(0.1 < peak(clip) < 0.5, f"{name} level")
        clips[name] = clip
    return clips


def with_guide(music, clips, anchor):
    # Use the same cue times as the phones. The actual app keeps speech in a separate player.
    mixed = music.copy()
    third = len(music) // 3
    finish = len(music) - round(2.65 * RATE)
    for start, name in [(0, "chime"), (third, anchor), (2 * third, "room"), (finish, "finish")]:
        clip = clips[name]
        end = start + len(clip)
        latest = end + RATE // 2
        check(latest <= len(music), f"{name} runs past the end")
        check(peak(mixed[start:latest]) < 0.001, f"{name} overlaps the score")
        mixed[start:end] += clip
    quiet = mixed[2 * third + len(clips["room"]):finish]
    check(len(quiet) >= 4 * RATE and peak(quiet) < 0.001, "Room listening interval")
    check(peak(mixed) < 0.5, "Combined digital peak")
    return mixed


def sample(folder, name, audio):
    folder.mkdir(parents=True, exist_ok=True)
    path = folder / f"Cove-{name}-30s.wav"
    credits = (APPLE / "cove_audio_credits.txt").read_text()
    subprocess.run([
        "ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "2", "-i", "-",
        "-metadata", f"title=Cove • {name}", "-metadata", f"comment={credits}",
        "-c:a", "pcm_s16le", str(path),
    ], input=audio.astype("<f4").tobytes(), check=True)
    check(peak(pcm(path) - audio) <= 1 / 32768, f"Listening copy changed the mix in {path}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mixes", type=Path, help="COVE_PCM_DIR used by render-android-cues.sh")
    parser.add_argument("--samples", type=Path, help="Export 30-second stereo examples here")
    args = parser.parse_args()
    clips = guide_clips()
    minimum_similarity, highest_peak = 1.0, 0.0
    for duration in (30, 90, 180):
        for mode in ("spatial", "centered"):
            for version in ("plain", "guided"):
                name = f"cove_{duration}_{mode}_{version}"
                with (args.mixes / f"{name}.csv").open() as f:
                    events = list(csv.reader(f))
                sides = {int(event[2]) for event in events}
                check(sides == ({0} if mode == "centered" else {-1, 0, 1}), f"{name} positions")
                swift = pcm(args.mixes / f"{name}.wav")
                aac = decode(ANDROID / f"{name}.m4a", 2)
                n = duration * RATE
                check(swift.shape == aac.shape == (n, 2), f"{name} length")
                score = similarity(swift, aac)
                check(score > 0.999, f"{name} AAC mismatch")
                minimum_similarity = min(minimum_similarity, score)
                for audio in (swift, aac):
                    for event in events:
                        check_note(audio, event, name)
                    end = n if version == "guided" else n - round(2.75 * RATE)
                    check(peak(audio[2 * n // 3 - RATE // 2:end]) < 0.001, f"{name} room")
                    check(peak(audio) < 0.3, f"{name} digital peak")
                    highest_peak = max(highest_peak, peak(audio))
                    if mode == "centered":
                        # PCM must match exactly. Lossy AAC can differ by a fraction of a PCM step.
                        tolerance = 0 if audio is swift else 1 / 32768
                        check(peak(audio[:, 0] - audio[:, 1]) <= tolerance, f"{name} channel mismatch")
                    if version == "guided":
                        for anchor in ("hands", "feet", "color"):
                            mixed = with_guide(audio, clips, anchor)
                            highest_peak = max(highest_peak, peak(mixed))
                if args.samples and duration == 30:
                    audio = swift if version == "plain" else with_guide(swift, clips, "hands")
                    sample(args.samples, f"{mode.title()}-{version.title()}", audio)
                print(f"{name} • {len(events)} notes • similarity {score:.6f}")
    print(f"Minimum similarity {minimum_similarity:.6f}, maximum sample peak {highest_peak:.4f}")
    print(f"Quiet time after the room prompt in 30 seconds: {7.35 - len(clips['room']) / RATE:.3f} s")


if __name__ == "__main__":
    main()
