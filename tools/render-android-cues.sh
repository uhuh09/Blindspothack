#!/bin/bash
# Regenerate Android audio assets after changing the shared score. Requires macOS, Xcode and FFmpeg.
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
output="${COVE_AUDIO_OUT:-$root/engine/audio/src/main/res/raw}"
credits="$root/engine/audio/src/main/assets"
if [[ -n "${COVE_AUDIO_OUT:-}" ]]; then credits="$output"; fi
media="$root/ios/Cove/Media"
mkdir -p "$output" "$credits"
output="$(cd "$output" && pwd)"
credits="$(cd "$credits" && pwd)"
if [[ -n "${COVE_PCM_DIR:-}" ]]; then
    mkdir -p "$COVE_PCM_DIR"
    COVE_PCM_DIR="$(cd "$COVE_PCM_DIR" && pwd)"
fi
build="$(mktemp -d)"
trap 'rm -rf "$build"' EXIT
cd "$build"
cp "$root/ios/Cove/Chimes.swift" "$root/ios/Shared/CuePlan.swift" .
cat > main.swift <<'SWIFT'
import Foundation
let chimes = Chimes(directory: URL(fileURLWithPath: CommandLine.arguments[1]))
for duration in [30,90,180] {
    for spatial in [true,false] {
        for spoken in [true,false] {
            let plan = CuePlan(duration: duration, spatial: spatial, spoken: spoken)
            let name = "cove_\(duration)_\(spatial ? "spatial":"centered")_\(spoken ? "guided":"plain")"
            try chimes.render(plan).write(to:URL(fileURLWithPath:name + ".wav"))
            let times = plan.notes.map { "\($0.at),\($0.pitch),\($0.side)" }.joined(separator: "\n")
            try times.write(toFile: name + ".csv", atomically: true, encoding: .utf8)
        }
    }
}
SWIFT
xcrun swiftc -O Chimes.swift CuePlan.swift main.swift -o render
./render "$media"
for wav in *.wav; do
    ffmpeg -nostdin -y -loglevel error -i "$wav" -c:a aac -b:a 112k -movflags +faststart "${wav%.wav}.m4a"
done
# Finish every encode before replacing the bundled tracks. Guide clips always stay separate.
cp ./*.m4a "$output/"
cp "$media/cove_audio_credits.txt" "$credits/"
for prompt in chime color feet finish hands room; do
    cp "$media/$prompt.mp3" "$output/"
done
if [[ -n "${COVE_PCM_DIR:-}" ]]; then
    cp ./*.wav ./*.csv "$COVE_PCM_DIR/"
fi
