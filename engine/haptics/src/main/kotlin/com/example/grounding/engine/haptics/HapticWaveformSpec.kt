package com.example.grounding.engine.haptics

import com.example.grounding.engine.intervention.HapticPattern

/**
 * Pure-Kotlin waveform definition so haptic pattern timing and amplitude bounds
 * are unit-testable on the JVM without an emulator.
 */
internal data class HapticWaveformSpec(
    val timingsMs: LongArray,
    val amplitudes: IntArray,
    val repeatIndex: Int,
) {
    init {
        require(timingsMs.isNotEmpty()) { "timingsMs must not be empty" }
        require(timingsMs.size == amplitudes.size) { "timingsMs and amplitudes must have the same length" }
        require(timingsMs.all { it > 0L }) { "All timings must be positive" }
        require(amplitudes.all { it in 0..255 }) { "Amplitudes must be in 0..255" }
        require(repeatIndex in -1 until timingsMs.size) { "repeatIndex out of range" }
    }

    companion object {
        // Provisional low-amplitude rhythmic patterns (architecture spec §2, §8, §11).
        // Kept deliberately gentle (<= 64/255) and predictable; subject to user testing.
        private const val PROVISIONAL_STEADY_PULSE_MS = 200L
        private const val PROVISIONAL_STEADY_REST_MS = 800L
        private const val PROVISIONAL_STEADY_AMPLITUDE = 64

        private const val PROVISIONAL_SLOW_PULSE_MS = 350L
        private const val PROVISIONAL_SLOW_REST_MS = 1_650L
        private const val PROVISIONAL_SLOW_AMPLITUDE = 48

        fun forPattern(pattern: HapticPattern): HapticWaveformSpec =
            when (pattern) {
                HapticPattern.STEADY_PULSE ->
                    HapticWaveformSpec(
                        timingsMs = longArrayOf(PROVISIONAL_STEADY_PULSE_MS, PROVISIONAL_STEADY_REST_MS),
                        amplitudes = intArrayOf(PROVISIONAL_STEADY_AMPLITUDE, 0),
                        repeatIndex = 0,
                    )

                HapticPattern.SLOW_PULSE ->
                    HapticWaveformSpec(
                        timingsMs = longArrayOf(PROVISIONAL_SLOW_PULSE_MS, PROVISIONAL_SLOW_REST_MS),
                        amplitudes = intArrayOf(PROVISIONAL_SLOW_AMPLITUDE, 0),
                        repeatIndex = 0,
                    )
            }
    }
}
