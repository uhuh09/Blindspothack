package com.example.grounding.core.model

/**
 * Per-profile audio and haptic configuration persisted locally (architecture spec §8, §14).
 * Gain values are in-app player gains only and never raise system media volume (rule #7).
 */
data class InterventionProfileConfig(
    val profile: GroundingProfile,
    val enabled: Boolean = true,
    val audioGain: Float = UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN,
    val preferHaptics: Boolean = profile == GroundingProfile.SILENT,
) {
    init {
        require(audioGain in UserPreferences.MIN_AUDIO_GAIN..UserPreferences.MAX_AUDIO_GAIN) {
            "audioGain must be within ${UserPreferences.MIN_AUDIO_GAIN}..${UserPreferences.MAX_AUDIO_GAIN}"
        }
    }
}
