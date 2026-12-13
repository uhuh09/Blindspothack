package com.example.grounding.engine.calibration

import com.example.grounding.core.model.TriggerCandidate

/**
 * One non-overlapping 30-second synthetic window, ending at monotonic elapsed [timestampMs].
 * [motionRms] is RMS linear acceleration in m/s² after removing gravity (0..100).
 * [screenActiveSeconds] measures active screen use (0..30), excluding idle display time.
 * [wearableBpm] is the window mean in beats/min (positive, at most 300). Pass null for a
 * missing feature. Each quality includes freshness (0..1, zero if absent). All three must
 * reach 0.8. These ranges are provisional constraints of the synthetic replay.
 */
data class FeatureWindow(
    val timestampMs: Long,
    val motionRms: Double?,
    val screenActiveSeconds: Double?,
    val wearableBpm: Double?,
    val motionQuality: Float,
    val screenQuality: Float,
    val wearableQuality: Float,
)

/** Research output only. Do not display scores or use these results to initiate an intervention. */
sealed interface DetectionResult {
    data object Observing : DetectionResult

    data class Abstain(
        val reason: Reason,
    ) : DetectionResult

    data class Candidate(
        val candidate: TriggerCandidate,
    ) : DetectionResult

    enum class Reason {
        CALIBRATING,
        TIMING,
        UNUSABLE_WINDOW,
        COOLDOWN,
    }
}
