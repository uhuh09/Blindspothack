package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile

/**
 * Provisional profile durations and phase schedules (architecture spec §8).
 * All timings are illustrative engineering defaults, not clinically validated durations.
 */
object GroundingProtocol {
    const val PROVISIONAL_STANDARD_DURATION_MS: Long = 5L * 60L * 1_000L
    const val PROVISIONAL_QUICK_DURATION_MS: Long = 60L * 1_000L
    const val PROVISIONAL_GENTLE_DURATION_MS: Long = 5L * 60L * 1_000L
    const val PROVISIONAL_VOICE_FREE_DURATION_MS: Long = 3L * 60L * 1_000L
    const val PROVISIONAL_EXTERNAL_FOCUS_DURATION_MS: Long = 3L * 60L * 1_000L
    const val PROVISIONAL_SILENT_DURATION_MS: Long = 90L * 1_000L

    private val standardBoundaries =
        listOf(
            0L to GroundingPhase.ARRIVAL,
            45_000L to GroundingPhase.SPATIAL_ORIENTATION,
            120_000L to GroundingPhase.SENSORY_GROUNDING,
            240_000L to GroundingPhase.REORIENTATION,
        )

    private val quickBoundaries =
        listOf(
            0L to GroundingPhase.ARRIVAL,
            10_000L to GroundingPhase.SPATIAL_ORIENTATION,
            25_000L to GroundingPhase.SENSORY_GROUNDING,
            50_000L to GroundingPhase.REORIENTATION,
        )

    private val threeMinuteBoundaries =
        listOf(
            0L to GroundingPhase.ARRIVAL,
            30_000L to GroundingPhase.SPATIAL_ORIENTATION,
            90_000L to GroundingPhase.SENSORY_GROUNDING,
            150_000L to GroundingPhase.REORIENTATION,
        )

    private val silentBoundaries =
        listOf(
            0L to GroundingPhase.ARRIVAL,
            20_000L to GroundingPhase.SENSORY_GROUNDING,
            75_000L to GroundingPhase.REORIENTATION,
        )

    /** Total duration in ms, or null for user-controlled continuous profiles ([GroundingProfile.AMBIENT]). */
    fun durationMs(profile: GroundingProfile): Long? =
        when (profile) {
            GroundingProfile.STANDARD -> PROVISIONAL_STANDARD_DURATION_MS
            GroundingProfile.QUICK -> PROVISIONAL_QUICK_DURATION_MS
            GroundingProfile.GENTLE -> PROVISIONAL_GENTLE_DURATION_MS
            GroundingProfile.VOICE_FREE -> PROVISIONAL_VOICE_FREE_DURATION_MS
            GroundingProfile.EXTERNAL_FOCUS -> PROVISIONAL_EXTERNAL_FOCUS_DURATION_MS
            GroundingProfile.SILENT -> PROVISIONAL_SILENT_DURATION_MS
            GroundingProfile.AMBIENT -> null
        }

    /** Phase boundaries as (startOffsetMs, phase) pairs in ascending offset order. */
    fun phaseSchedule(profile: GroundingProfile): List<Pair<Long, GroundingPhase>> =
        when (profile) {
            GroundingProfile.STANDARD,
            GroundingProfile.GENTLE,
            -> standardBoundaries

            GroundingProfile.QUICK -> quickBoundaries

            GroundingProfile.VOICE_FREE,
            GroundingProfile.EXTERNAL_FOCUS,
            -> threeMinuteBoundaries

            GroundingProfile.SILENT -> silentBoundaries

            GroundingProfile.AMBIENT -> listOf(0L to GroundingPhase.ARRIVAL)
        }

    fun phaseAt(
        profile: GroundingProfile,
        elapsedMs: Long,
    ): GroundingPhase {
        require(elapsedMs >= 0L) { "elapsedMs must be non-negative" }
        return phaseSchedule(profile).last { (startMs, _) -> elapsedMs >= startMs }.second
    }

    fun hapticPatternFor(profile: GroundingProfile): HapticPattern =
        when (profile) {
            GroundingProfile.GENTLE -> HapticPattern.SLOW_PULSE
            else -> HapticPattern.STEADY_PULSE
        }
}
