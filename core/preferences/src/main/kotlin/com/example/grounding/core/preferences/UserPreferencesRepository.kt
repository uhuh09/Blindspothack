package com.example.grounding.core.preferences

import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Contract for reading and updating non-sensitive user preferences (architecture spec §14).
 * Sensitive history and feedback belong in the encrypted database, never here.
 */
interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    val automationLevel: Flow<AutomationLevel>

    suspend fun setDefaultProfile(profile: GroundingProfile)

    suspend fun setAutomationLevel(level: AutomationLevel)

    suspend fun setSilentFallbackEnabled(enabled: Boolean)

    /** Persists the playback level after the user previews and confirms it. */
    suspend fun setInitialAudioGain(gain: Float)

    suspend fun setHistoryEnabled(enabled: Boolean)

    /** Resets settings back to safe manual-only defaults (used on consent withdrawal). */
    suspend fun resetToSafeDefaults()
}
