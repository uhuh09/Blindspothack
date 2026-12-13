"""Build Cove's short acoustic cues. Only this developer tool can fetch source files.

Dependencies: Python 3 and NumPy. The apps use bundled recordings without network access.
Sources and attribution: ios/Cove/Media/cove_audio_credits.txt
"""
import argparse
import hashlib
import io
import urllib.request
import wave
import zipfile
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
ORIGINAL = 44100
OUTPUT = 24000
SECONDS = 3
VCSL = "https://raw.githubusercontent.com/sgossner/VCSL/c1ea7bcc3c7309650ab0da9d15c9cd1fbc4a4c7e/"
HARP = VCSL + "Chordophones/Composite%20Chordophones/Concert%20Harp/"
VIBES = VCSL + "Idiophones/Struck%20Idiophones/Vibraphone/Soft%20Mallets/"
KEMAR = "https://sound.media.mit.edu/resources/KEMAR/"
# Filename, original fundamental (Hz), SHA-256. Retune recordings, never synthesize a carrier.
SOURCES = {
    "B": ("KSHarp_B3_mf1.wav", 245.5, "f6f71be8c640822ef48a448b245585659acdfcc7ed5774e10f37be2fc02fcab4"),
    "D": ("KSHarp_D4_mf1.wav", 291.75, "ebfde8aab4411019e37e3426f4dd88d6a52a38c2d0261d7f10ec63d8ff584dc7"),
    "F": ("KSHarp_F4_mf1.wav", 349.25, "db27ebbb37334c10e06f2ae63f4d9ff555e4d11704fcc6f0bcf503863867e577"),
    "A": ("KSHarp_A4_mf1.wav", 437.25, "3665f3975cad4a33f46784aa4f896f4b4319ba2b7831e892d975bc38c9f09f23"),
    "C3": ("Vibes_soft_C3_v2_rr1_Main.wav", 261.5, "83950902ab4323f372bbf81b924fc05c6bd0ea42c9742db44464d562c20414bf"),
    "E3": ("Vibes_soft_E3_v2_rr1_Main.wav", 329.5, "268f0a703ca5e394533913bce3760e8c06661a5d72841601ade887ea72a00312"),
    "G3": ("Vibes_soft_G3_v2_rr1_Main.wav", 392.0, "ecd350b0fec96ce465a185c44a9c3b2ee966d6b56784c27c17d42e9b5d887882"),
}
SCORE = {220: ("B", "C3"), 247: ("B", "C3"), 262: ("B", "C3"), 294: ("D", "C3"),
         330: ("F", "E3"), 370: ("F", "G3"), 392: ("A", "G3")}
HRIR_SHA = "a48e73137390626ef1e45d1de6a4d98530c6aa570e71b40f7c4442241ed5fa22"


def source(folder, base, name, checksum, fetch):
    path = folder / name
    if not path.exists() and fetch:
        with urllib.request.urlopen(base + name, timeout=45) as stream:
            data = stream.read(8 * 1024 * 1024)
        if hashlib.sha256(data).hexdigest() != checksum:
            raise ValueError(f"Unexpected download for {name}")
        path.write_bytes(data)
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != checksum:
        raise ValueError(f"Unexpected source for {name}")
    return data


def stereo(data):
    with wave.open(io.BytesIO(data)) as wav:
        if wav.getparams()[:3] != (2, 2, ORIGINAL):
            raise ValueError("Expected stereo 44.1 kHz signed 16-bit PCM")
        return np.frombuffer(wav.readframes(wav.getnframes()), "<i2").reshape(-1, 2) / 32768.0


def rms(x):
    return np.sqrt(np.mean(x * x))


def smooth_rise(x):
    return 0.5 - 0.5 * np.cos(np.pi * np.clip(x, 0, 1))


def retune(mono, measured, target):
    # Trim pre-roll while retaining the string pluck and mallet contact.
    start = max(0, np.argmax(abs(mono) > 0.045 * max(abs(mono))) - int(0.004 * ORIGINAL))
    pos = start + np.arange(ORIGINAL * SECONDS) * target / measured
    signal = np.interp(pos, np.arange(len(mono)), mono, right=0)
    return signal / rms(signal[:ORIGINAL // 3])


def instrument(notes, pitch):
    harp, mallet = SCORE[pitch]
    attack = retune(notes[harp], SOURCES[harp][1], pitch)
    body = retune(notes[mallet], SOURCES[mallet][1], pitch)
    # Put the ring behind the pluck, aligning their first quarter second within one cycle.
    start, n = int(0.012 * ORIGINAL), ORIGINAL // 4
    offsets = range(start, start + round(ORIGINAL / pitch))
    delay = max(offsets, key=lambda i: np.sum(attack[i:i+n] * body[:n]))
    t = np.arange(len(attack)) / ORIGINAL
    dry = attack * 0.82
    dry[delay:] += 0.44 * body[:-delay] * np.exp(-0.82 * t[delay:])
    return dry * smooth_rise(t / 0.022) * smooth_rise((SECONDS - t) / 1.18)


def spatialize(mono, hrir):
    # Convolve both ears separately at the measurement rate, preserving phase and inter-ear delay.
    stereo_ir = np.stack([np.convolve(mono, ear) for ear in hrir.T], axis=1)[:len(mono)]
    # Low-pass before converting to 24 kHz. Both ends of the source fade to silence.
    f = np.fft.rfftfreq(len(mono), 1 / ORIGINAL)
    response = smooth_rise((f - 60) / 80) * smooth_rise((11000 - f) / 3500)
    spectrum = np.fft.rfft(stereo_ir, axis=0) * response[:, None]
    count = OUTPUT * SECONDS
    audio = np.fft.irfft(spectrum[:count // 2 + 1], n=count, axis=0) * (OUTPUT / ORIGINAL)
    # A single stereo gain keeps the measured difference between the ears.
    audio *= min(0.060 / rms(audio[:int(0.4 * OUTPUT)]), 0.245 / np.max(abs(audio)))
    return np.rint(audio * 32767).astype("<i2")


def save(path, pcm):
    with wave.open(str(path), "wb") as wav:
        wav.setparams((2, 2, OUTPUT, 0, "NONE", "PCM"))
        wav.writeframes(pcm.tobytes())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("cache", type=Path, help="Directory containing the eight original files")
    parser.add_argument("--fetch", action="store_true", help="Download missing originals into cache")
    parser.add_argument("--output", type=Path, default=ROOT / "ios/Cove/Media")
    args = parser.parse_args()
    args.cache.mkdir(parents=True, exist_ok=True)
    args.output.mkdir(parents=True, exist_ok=True)
    notes = {}
    for key, (name, _, sha) in SOURCES.items():
        base = HARP if name.startswith("KSHarp") else VIBES
        notes[key] = stereo(source(args.cache, base, name, sha, args.fetch)).mean(axis=1)
    data = source(args.cache, KEMAR, "diffuse.zip", HRIR_SHA, args.fetch)
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        front = stereo(archive.read("elev0/H0e000a.wav"))
        right = stereo(archive.read("elev0/H0e050a.wav"))
    if not np.array_equal(front[:, 0], front[:, 1]) or right.shape != (128, 2):
        raise ValueError("Unexpected KEMAR measurements")
    for pitch in SCORE:
        mono = instrument(notes, pitch)
        save(args.output / f"cove_{pitch}_center.wav", spatialize(mono, front))
        if pitch in (330, 370, 392):  # The only lateral notes in CuePlan and the sound preview.
            pair = spatialize(mono, right)
            save(args.output / f"cove_{pitch}_right.wav", pair)
            save(args.output / f"cove_{pitch}_left.wav", pair[:, ::-1])


if __name__ == "__main__":
    main()
