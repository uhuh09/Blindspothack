"""Optional regeneration. Use the v1.0 Kokoro ONNX int8 model and voice bank.
Usage: python make_voice.py /path/to/model.onnx /path/to/voices.bin
Requires kokoro-onnx, lameenc, numpy. Building the HTML needs none of these.
"""
from pathlib import Path
import sys, base64, json
import numpy as np
import lameenc
from kokoro_onnx import Kokoro

prompts = {
    "chime": "Notice where each chime seems to come from.",
    "hands": "Feel what your hands are touching. Notice the texture.",
    "feet": "Notice the surface supporting your feet.",
    "color": "Find a color nearby. Notice where it gets lighter, or darker.",
    "room": "As the chimes fade, listen for one sound in the room.",
    "finish": "That's the end. Take your time.",
    "test": "This is the guide voice."
}
model = Kokoro(*sys.argv[1:3])
bank = {}
for key,text in prompts.items():
    signal, rate = model.create(text,voice='af_heart',speed=.91,lang='en-us')
    # Soft onset and a conservative maximum level before the user's own gain.
    signal = signal * (0.53 / max(1e-5,float(np.max(abs(signal)))))
    n = int(.035*rate)
    signal[:n] *= np.linspace(0,1,n)
    signal[-n:] *= np.linspace(1,0,n)
    enc=lameenc.Encoder()
    enc.set_bit_rate(80)
    enc.set_in_sample_rate(rate)
    enc.set_channels(1)
    enc.set_quality(2)
    data=enc.encode((signal*32767).astype('<i2').tobytes()) + enc.flush()
    bank[key]=base64.b64encode(data).decode()
    print(key,round(len(signal)/rate,2))
Path('assets/voice.js').write_text('const clips = '+json.dumps(bank,indent=1)+';\n')
