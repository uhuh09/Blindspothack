package com.example.grounding.core.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.grounding.core.model.AutomationLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class UserPreferencesDataSourceTest {
    private fun source(values: Flow<Preferences>) =
        UserPreferencesDataSource(
            object : DataStore<Preferences> {
                override val data = values

                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                    error("Restoring options must not rewrite them")
            },
        )

    @Test
    fun malformedOrMissingAutomationStaysManual() =
        runTest {
            val key = "automation_level"
            for (saved in listOf(
                emptyPreferences(),
                preferencesOf(stringPreferencesKey(key) to "RETIRED"),
                preferencesOf(booleanPreferencesKey(key) to true),
                preferencesOf(intPreferencesKey(key) to 2),
            )) {
                assertEquals(AutomationLevel.MANUAL_ONLY, source(flowOf(saved)).automationLevel.first())
            }
        }

    @Test
    fun knownValueStillDecodes() =
        runTest {
            val level = AutomationLevel.GENTLE_CHECK_IN
            val saved = preferencesOf(stringPreferencesKey("automation_level") to level.name)
            assertEquals(level, source(flowOf(saved)).automationLevel.first())
        }

    @Test
    fun unreadableAutomationStaysManual() =
        runTest {
            val options = source(flow { throw IOException("synthetic read error") })
            assertEquals(AutomationLevel.MANUAL_ONLY, options.automationLevel.first())
        }
}
