package com.example.grounding.core.model

/**
 * One normalized reading on the signal bus (architecture spec §6.2).
 *
 * [timestampMs] is monotonic elapsed time, never wall-clock time: it is used for
 * windowing and cooldowns and must not jump when the user changes the clock.
 * Raw events are short-lived and must never be persisted (docs/safety-and-privacy.md).
 */
data class SignalEvent(
    val type: SignalType,
    val timestampMs: Long,
    val values: List<Float>,
    /** 0.0 (unusable) .. 1.0 (fully trusted). */
    val quality: Float,
    val source: SignalSource,
)

enum class SignalType {
    ACCELEROMETER,
    GYROSCOPE,
    SCREEN_STATE,
    APP_TRANSITION,
    HEART_RATE,
    HRV,
    HEADPHONE_STATE,
    USER_REPORT,
}

enum class SignalSource {
    PHONE,
    WEARABLE,
    USER,
}
