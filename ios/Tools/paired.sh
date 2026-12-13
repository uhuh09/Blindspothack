#!/bin/bash
# Use only with a dedicated, booted simulator pair and a Debug build.
# Usage: bash Tools/paired.sh PHONE_UDID WATCH_UDID path/to/Cove.app outdir [background]
set -euo pipefail
P=$1
W=$2
APP=$3
OUT=$4
B=org.blindspot.cove
WB=$B.watchkitapp
mkdir -p "$OUT"
xcrun simctl install "$P" "$APP"
xcrun simctl install "$W" "$APP/Watch/CoveWatch.app"
phone=$(xcrun simctl get_app_container "$P" "$B" data)/Documents/trace.csv
watch=$(xcrun simctl get_app_container "$W" "$WB" data)/Documents/trace.csv
# The debug-only trace is append-only. Copy only new rows, with one header.
lines() { if [ -f "$1" ]; then wc -l < "$1"; else echo 1; fi; }
flag=$(dirname "$phone")/.cove-pair-test
touch "$flag"
trap 'rm -f "$flag"' EXIT
ph=$(lines "$phone")
wa=$(lines "$watch")
xcrun simctl launch --terminate-running-process "$P" "$B" -CoveTrace
sleep 5
if [ "${5:-}" = background ]; then
    xcrun simctl launch "$P" com.apple.Preferences
    sleep 7
fi
xcrun simctl launch --terminate-running-process "$W" "$WB" -CoveTrace -CoveWatchStart
sleep 11
xcrun simctl io "$W" screenshot "$OUT/watch.png"
xcrun simctl io "$P" screenshot "$OUT/phone.png"
if [ "${5:-}" != background ]; then
    xcrun simctl launch "$P" com.apple.Preferences
fi
sleep 33
{ head -1 "$phone"; tail -n +$((ph+1)) "$phone"; } > "$OUT/phone.csv"
{ head -1 "$watch"; tail -n +$((wa+1)) "$watch"; } > "$OUT/watch.csv"
cat "$OUT/phone.csv" "$OUT/watch.csv"
grep -q 'phone-finished' "$OUT/phone.csv"
grep -q 'watch-playing' "$OUT/watch.csv"
