package com.example.grounding.core.model

/**
 * Non-sensitive user preferences stored in DataStore (architecture spec §14).
 * Defaults resolve in the safe direction: manual-only, no silent fallback unless enabled,
 * and a modest provisional starting player gain that never changes system media volume.
 */
data class UserPreferences(
    val defaultProfile: GroundingProfile = GroundingProfile.STANDARD,
    val automationLevel: AutomationLevel = AutomationLevel.MANUAL_ONLY,
    val silentFallbackEnabled: Boolean = false,
    val initialAudioGain: Float = PROVISIONAL_INITIAL_AUDIO_GAIN,
    val historyEnabled: Boolean = true,
) {
    init {
        require(initialAudioGain in MIN_AUDIO_GAIN..MAX_AUDIO_GAIN) {
            "initialAudioGain must be within $MIN_AUDIO_GAIN..$MAX_AUDIO_GAIN"
        }
    }

    companion object {
        /** Provisional starting player gain (architecture spec §11, rule #7). */
        const val PROVISIONAL_INITIAL_AUDIO_GAIN: Float = 0.65f
        const val MIN_AUDIO_GAIN: Float = 0.10f
        const val MAX_AUDIO_GAIN: Float = 1.00f
    }
}
