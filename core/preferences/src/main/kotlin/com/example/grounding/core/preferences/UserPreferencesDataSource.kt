package com.example.grounding.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.grounding.core.model.AutomationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Non-sensitive settings only (architecture spec §14). Anything describing the user's
 * state or history belongs in the encrypted database, not here.
 */
class UserPreferencesDataSource(
    private val dataStore: DataStore<Preferences>,
) {
    val automationLevel: Flow<AutomationLevel> =
        dataStore.data.map { prefs ->
            val stored = prefs[Keys.AUTOMATION_LEVEL] ?: return@map AutomationLevel.MANUAL_ONLY
            // An unknown stored value (e.g. after a downgrade) must not escalate automation.
            AutomationLevel.entries.firstOrNull { it.name == stored } ?: AutomationLevel.MANUAL_ONLY
        }

    suspend fun setAutomationLevel(level: AutomationLevel) {
        dataStore.edit { it[Keys.AUTOMATION_LEVEL] = level.name }
    }

    private object Keys {
        val AUTOMATION_LEVEL = stringPreferencesKey("automation_level")
    }
}
