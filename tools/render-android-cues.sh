#!/bin/bash
# Regenerate Android audio assets after changing the shared score. Requires macOS, Xcode and FFmpeg.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
output="$root/engine/audio/src/main/res/raw"
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT
cd "$build"
# Exclude the iOS-only playback and audio-routing classes.
sed '/^\/\/\/ No microphone/,$d' "$root/ios/Cove/Audio.swift" > Audio.swift
cp "$root/ios/Shared/CuePlan.swift" .
cat > main.swift <<'SWIFT'
import Foundation
let chimes = Chimes()
for duration in [30,90,180] {
    for spatial in [true,false] {
        for spoken in [true,false] {
            let plan = CuePlan(duration: duration, spatial: spatial, spoken: spoken)
            let name = "cove_\(duration)_\(spatial ? "spatial":"centered")_\(spoken ? "guided":"plain")"
            try chimes.render(plan).write(to:URL(fileURLWithPath:name + ".wav"))
        }
    }
}
SWIFT
xcrun swiftc -O Audio.swift CuePlan.swift main.swift -o render
./render
mkdir -p "$output"
for wav in *.wav; do
    ffmpeg -nostdin -y -loglevel error -i "$wav" -c:a aac -b:a 80k -movflags +faststart "$output/${wav%.wav}.m4a"
done
for prompt in chime color feet finish hands room; do
    cp "$root/ios/Cove/Media/$prompt.mp3" "$output/"
done
