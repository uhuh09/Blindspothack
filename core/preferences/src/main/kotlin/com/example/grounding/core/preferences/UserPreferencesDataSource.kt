package com.example.grounding.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Non-sensitive settings only (architecture spec §14). Anything describing the user's
 * state or history belongs in the encrypted database, not here.
 */
class UserPreferencesDataSource(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {
    override val preferences: Flow<UserPreferences> =
        dataStore.data.map { prefs ->
            UserPreferences(
                defaultProfile = parseProfile(prefs[Keys.DEFAULT_PROFILE]),
                automationLevel = parseAutomationLevel(prefs[Keys.AUTOMATION_LEVEL]),
                silentFallbackEnabled = prefs[Keys.SILENT_FALLBACK_ENABLED] ?: false,
                initialAudioGain = parseAudioGain(prefs[Keys.INITIAL_AUDIO_GAIN]),
                historyEnabled = prefs[Keys.HISTORY_ENABLED] ?: true,
            )
        }

    override val automationLevel: Flow<AutomationLevel> =
        preferences.map { it.automationLevel }

    override suspend fun setDefaultProfile(profile: GroundingProfile) {
        dataStore.edit { it[Keys.DEFAULT_PROFILE] = profile.name }
    }

    override suspend fun setAutomationLevel(level: AutomationLevel) {
        // AUTOMATIC_AMBIENT stays unreachable until Phase 4+ validation (docs/safety-and-privacy.md #3).
        require(level != AutomationLevel.AUTOMATIC_AMBIENT) {
            "AUTOMATIC_AMBIENT is experimental and cannot be enabled before validation"
        }
        dataStore.edit { it[Keys.AUTOMATION_LEVEL] = level.name }
    }

    override suspend fun setSilentFallbackEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SILENT_FALLBACK_ENABLED] = enabled }
    }

    override suspend fun setInitialAudioGain(gain: Float) {
        require(!gain.isNaN() && !gain.isInfinite()) { "initialAudioGain must be finite" }
        val clamped = gain.coerceIn(UserPreferences.MIN_AUDIO_GAIN, UserPreferences.MAX_AUDIO_GAIN)
        dataStore.edit {
            it[Keys.INITIAL_AUDIO_GAIN] = clamped
            it.remove(Keys.UNPREVIEWED_AUDIO_GAIN)
        }
    }

    override suspend fun setHistoryEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HISTORY_ENABLED] = enabled }
    }

    override suspend fun resetToSafeDefaults() {
        dataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun parseProfile(stored: String?): GroundingProfile =
        stored?.let { name -> GroundingProfile.entries.firstOrNull { it.name == name } }
            ?: GroundingProfile.STANDARD

    private fun parseAutomationLevel(stored: String?): AutomationLevel {
        if (stored == null) return AutomationLevel.MANUAL_ONLY
        // Unknown or experimental stored values must not escalate automation (docs/conventions.md, rule #3).
        val parsed = AutomationLevel.entries.firstOrNull { it.name == stored } ?: AutomationLevel.MANUAL_ONLY
        return if (parsed == AutomationLevel.AUTOMATIC_AMBIENT) AutomationLevel.MANUAL_ONLY else parsed
    }

    private fun parseAudioGain(stored: Float?): Float {
        if (stored == null || stored.isNaN() || stored.isInfinite()) {
            return UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN
        }
        return stored.coerceIn(UserPreferences.MIN_AUDIO_GAIN, UserPreferences.MAX_AUDIO_GAIN)
    }

    internal object Keys {
        val DEFAULT_PROFILE = stringPreferencesKey("default_profile")
        val AUTOMATION_LEVEL = stringPreferencesKey("automation_level")
        val SILENT_FALLBACK_ENABLED = booleanPreferencesKey("silent_fallback_enabled")
        val INITIAL_AUDIO_GAIN = floatPreferencesKey("previewed_initial_audio_gain")
        val UNPREVIEWED_AUDIO_GAIN = floatPreferencesKey("initial_audio_gain")
        val HISTORY_ENABLED = booleanPreferencesKey("history_enabled")
    }
}
