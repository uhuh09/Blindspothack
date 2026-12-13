package com.example.grounding.testing

import com.example.grounding.core.model.SignalEvent
import com.example.grounding.core.model.SignalSource
import com.example.grounding.core.model.SignalType

/**
 * Builders for replayable synthetic sensor streams, so detection can be tested
 * without human exposure (architecture spec §15). Never commit real user recordings.
 */
object SyntheticSignals {
    /** A perfectly still phone: constant gravity on the z axis, sampled every [intervalMs]. */
    fun stillAccelerometer(
        startMs: Long,
        durationMs: Long,
        intervalMs: Long = 200L,
        quality: Float = 1f,
    ): List<SignalEvent> =
        (startMs until startMs + durationMs step intervalMs).map { t ->
            SignalEvent(
                type = SignalType.ACCELEROMETER,
                timestampMs = t,
                values = listOf(0f, 0f, 9.81f),
                quality = quality,
                source = SignalSource.PHONE,
            )
        }
}
