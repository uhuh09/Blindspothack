# Pulse check on Apple Watch

Cove can look for two changes in pulse during a quiet period that you start. Ordinary events can meet this rule. A change can also go unnoticed. Use **Wrist only** or **Check in** any time you want to begin yourself.

## Try it

1. Sit somewhere safe. Open Cove on Apple Watch, tap **Pulse check** if visible, or open **Check in** and scroll down to **Pulse check**. Keep Cove frontmost for up to 15 minutes.
2. Leave **Auto-start taps** off and choose **Begin check** for a private question. **Yes** or **Unsure** offers **Start taps**. **No / Skip** closes the question. No answer is saved or sent.
3. Alternatively, turn on **Auto-start taps** and choose **Enable once**. If two readings meet the rule, Cove requests one alert tap and shows a five-second countdown. Choose **Cancel** during the countdown or **End** during the 30-second wrist exercise. The next run defaults to asking first.
4. On a physical Watch, allow read access to heart rate and access to motion when prompted. Insufficient quiet history, missing motion or infrequent pulse readings can prevent a prompt. [Apple describes how measurement intervals vary](https://support.apple.com/en-lamr/120277).

This action cannot start phone audio. Each run permits at most one prompt or one wrist exercise. Leaving Cove, a conflicting session, loss of extended runtime, or the 15-minute limit ends the check. If the display is asleep and Cove is still frontmost, a match can invite a glance. The app must become active within ten seconds with the match still fresh. Losing focus, motion or stale evidence during countdown cancels playback.

## What the Watch checks

The [Watch adapter](../ios/Wrist/PulseSensors.swift) requests read-only heart rate from HealthKit and gravity-free wrist motion from Core Motion. It starts no workout, writes no health data and saves no readings or query anchors. The reference uses 12–60 recent, sedentary Apple Watch readings at least 30 seconds apart, selected from the most recent 300 heart-rate samples in the previous 48 hours. User-entered samples are excluded.

The [rule and one-use gate](../ios/Shared/PulseCheck.swift) use provisional engineering thresholds. Both new readings must be on the same side of the median, at least 15 bpm away or four scaled median absolute deviations away, whichever is larger. Readings must be 20 seconds to six minutes apart and arrive within 15 seconds of measurement. Wrist acceleration must stay at or below 0.35 m/s² for 15 seconds before the first reading and through confirmation, with no gap over one second. Movement or invalid evidence clears the candidate.

These thresholds have no clinical validation. The [earlier synthetic experiment](watch-check-in.md) tested a different rule. Its results do not estimate this version’s accuracy. No zero-false-alarm or symptom detection claim is supported.

## Reproduce the demo

Use the **CoveWatch** scheme in Xcode with a watchOS simulator and a Debug build. **Pulse check** shows **Simulated readings**. The demo accelerates the sample history, then runs the actual countdown and wrist controls at normal speed. Launch arguments `-CovePulseDemo ask` and `-CovePulseDemo auto` skip setup in that configuration only. Physical devices use the sensor adapter. Sign the Watch target with a profile that includes HealthKit.

- [Question on simulated readings](../ios/Evidence/Cove-Pulse-Ask.mp4)
- [Automatic wrist exercise on simulated readings](../ios/Evidence/Cove-Pulse-Auto.mp4)
- [Rule and gate tests](../ios/CoveTests/PulseCheckTests.swift) and [Watch UI tests](../ios/CoveWatchUITests/)

## Before a device trial

Verify permission refusal, limited history, available sample metadata and timing on the intended Watch. Check wrist-down behavior, alert strength, interruption by a phone session, Cancel, End and expiry. Confirm a second run requires a new opt-in. The simulator cannot establish these physical behaviors or assess real-world accuracy.
