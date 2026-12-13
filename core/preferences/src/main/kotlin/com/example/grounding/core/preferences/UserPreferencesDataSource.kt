package com.example.grounding.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.grounding.core.model.AutomationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Non-sensitive settings only (architecture spec §14). Anything describing the user's
 * state or history belongs in the encrypted database, not here.
 */
class UserPreferencesDataSource(
    private val dataStore: DataStore<Preferences>,
) {
    val automationLevel: Flow<AutomationLevel> =
        dataStore.data
            .map { prefs ->
                // Keys can survive a change in their stored type after a downgrade.
                val stored = prefs.asMap()[Keys.AUTOMATION_LEVEL] as? String
                AutomationLevel.entries.firstOrNull { it.name == stored } ?: AutomationLevel.MANUAL_ONLY
            }.catch { error ->
                if (error !is IOException) throw error
                emit(AutomationLevel.MANUAL_ONLY)
            }

    suspend fun setAutomationLevel(level: AutomationLevel) {
        dataStore.edit { it[Keys.AUTOMATION_LEVEL] = level.name }
    }

    private object Keys {
        val AUTOMATION_LEVEL = stringPreferencesKey("automation_level")
    }
}
