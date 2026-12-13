"""Optional regeneration. Use the v1.0 Kokoro ONNX int8 model and voice bank.
Usage: python make_voice.py /path/to/model.onnx /path/to/voices.bin
Requires kokoro-onnx, lameenc, numpy. Building the app needs none of these.
"""
from pathlib import Path
import sys
import numpy as np
import lameenc
from kokoro_onnx import Kokoro

prompts = {
    "chime": "If you like, follow one chime.",
    "hands": "Notice one texture under your fingers.",
    "feet": "Notice the surface supporting your feet.",
    "color": "See if you can find one color nearby.",
    "room": "Notice a sound around you, or a moment of quiet.",
    "finish": "That's the end. Take your time.",
    "test": "This is the guide voice."
}
model = Kokoro(*sys.argv[1:3])
for key,text in prompts.items():
    signal, rate = model.create(text,voice='af_heart',speed=.91,lang='en-us')
    # Match average clip levels with a separate peak limit. Never change device volume.
    rms = float(np.sqrt(np.mean(signal ** 2)))
    signal = signal * min(0.052 / max(1e-5, rms), 0.42 / max(1e-5, float(np.max(abs(signal)))))
    n = int(.035*rate)
    signal[:n] *= np.linspace(0,1,n)
    signal[-n:] *= np.linspace(1,0,n)
    enc=lameenc.Encoder()
    enc.set_bit_rate(80)
    enc.set_in_sample_rate(rate)
    enc.set_channels(1)
    enc.set_quality(2)
    data=enc.encode((signal*32767).astype('<i2').tobytes()) + enc.flush()
    (Path(__file__).resolve().parent.parent / "Cove" / "Media" / (key + ".mp3")).write_bytes(data)
    print(key,round(len(signal)/rate,2))
