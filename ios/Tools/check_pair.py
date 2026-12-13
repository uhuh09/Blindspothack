"""Match app-level timestamps. Does not measure sound or vibration output."""
import csv
import sys
from pathlib import Path
from statistics import median

folder = Path(sys.argv[1]) if len(sys.argv)>1 else Path("Evidence")
prefix = sys.argv[2] if len(sys.argv)>2 else ""

def rows(name):
    with (folder/(prefix+name+".csv")).open() as handle:
        result = []
        for r in csv.DictReader(handle):
            result.append((r["event"], *(float(r[k]) for k in ("epoch_s","target_s","observed_s"))))
        return result

p, w = rows("phone"), rows("watch")
start = next(r for r in p if r[0]=="phone-playing")
joined = next(r for r in w if r[0]=="watch-playing")
assert start[2]==joined[2], "Watch did not receive the same origin"
print("Watch received schedule relative to origin, seconds:", round(joined[1]-start[2],3))
for e,stamp,t,pos in p:
    if e=="scene-background":
        print("Background entered relative to origin, seconds:",round(stamp-start[2],3))
for e,stamp,t,pos in w:
    if e=="request-start":
        print("Watch request to first planned cue, seconds:", round(start[2]+0.18-stamp,3))
# phone epoch is sampled just after reading AVAudioPlayer.currentTime.
# Interpolate at playback rate 1 to estimate the phone's scheduled cue epoch.
audio = {t:stamp-pos+t for event,stamp,t,pos in p if event=="phone"}
commands = [(t,stamp) for event,stamp,t,_ in w if event=="watch"]
assert len(commands)==len(dict(commands)), "Repeated wrist cue"
assert len(audio)==8 and any(r[0]=="phone-finished" for r in p)
errors = [1000*abs(stamp-audio[t]) for t,stamp in commands if t in audio]
print(f"Matched {len(errors)}/{len(audio)} chimes. Median absolute gap {median(errors):.1f} ms, max {max(errors):.1f} ms.")
print("Missing wrist targets, seconds:",sorted(set(audio)-set(dict(commands))))
print("Phone completed, seconds from origin:",round(next(r[1] for r in p if r[0]=="phone-finished")-start[2],3))
