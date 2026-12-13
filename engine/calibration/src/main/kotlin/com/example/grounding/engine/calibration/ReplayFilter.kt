package com.example.grounding.engine.calibration

import com.example.grounding.engine.detection.FeatureKind

/**
 * One independent, synthetic replay. The detector only sees windows, never event labels.
 * Withhold a candidate if motion or pulse was already elevated before the evidence began,
 * e.g. when the phone comes to rest after a walk. No hooks for audio or external alerts.
 */
class ReplayFilter {
    enum class Decision { LEARNING, OBSERVING, SKIPPED, COOLDOWN, WITHHELD, CANDIDATE }

    private val detector = SyntheticChangeDetector()
    private val recent = ArrayDeque<Boolean>()

    fun accept(window: FeatureWindow): Decision {
        val result = detector.accept(window)
        if (result is DetectionResult.Abstain) {
            recent.clear()
            return when (result.reason) {
                DetectionResult.Reason.CALIBRATING -> Decision.LEARNING
                DetectionResult.Reason.COOLDOWN -> Decision.COOLDOWN
                else -> Decision.SKIPPED
            }
        }

        // Inspect only the two minutes BEFORE the sustained change. Never use future windows.
        if (recent.size == CONTEXT + EVIDENCE) recent.removeFirst()
        recent.addLast(
            checkNotNull(window.motionRms) <= reference(FeatureKind.MOTION) + MOTION_MARGIN &&
                checkNotNull(window.wearableBpm) <= reference(FeatureKind.WEARABLE) + PULSE_MARGIN,
        )
        if (result !is DetectionResult.Candidate) return Decision.OBSERVING
        return if (recent.size == CONTEXT + EVIDENCE && recent.take(CONTEXT).all { it }) {
            Decision.CANDIDATE
        } else {
            Decision.WITHHELD
        }
    }

    private fun reference(kind: FeatureKind) = checkNotNull(detector.baselineFor(kind)).median

    private companion object {
        // Provisional engineering margins for the synthetic confounder test only. No clinical thresholds.
        const val MOTION_MARGIN = 0.40 // m/s² above the synthetic median
        const val PULSE_MARGIN = 8.0 // beats/min above the synthetic median
        const val CONTEXT = 4
        val EVIDENCE = (SyntheticChangeDetector.SUSTAINED_MS / SyntheticChangeDetector.WINDOW_MS).toInt()
    }
}
