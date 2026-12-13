package com.example.grounding.core.preferences

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.UserPreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserPreferencesDataSourceTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `emits safe defaults when DataStore is empty`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    tempFolder.newFile("empty.preferences_pb")
                }
            val source = UserPreferencesDataSource(dataStore)

            val prefs = source.preferences.first()
            assertEquals(GroundingProfile.STANDARD, prefs.defaultProfile)
            assertEquals(AutomationLevel.MANUAL_ONLY, prefs.automationLevel)
            assertFalse(prefs.silentFallbackEnabled)
            assertEquals(UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN, prefs.initialAudioGain, 0.001f)
            assertTrue(prefs.historyEnabled)
        }

    @Test
    fun `persists profile, silent fallback, audio gain, and history toggle`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    tempFolder.newFile("updates.preferences_pb")
                }
            val source = UserPreferencesDataSource(dataStore)

            source.setDefaultProfile(GroundingProfile.GENTLE)
            source.setSilentFallbackEnabled(true)
            source.setInitialAudioGain(0.42f)
            source.setHistoryEnabled(false)

            val prefs = source.preferences.first()
            assertEquals(GroundingProfile.GENTLE, prefs.defaultProfile)
            assertTrue(prefs.silentFallbackEnabled)
            assertEquals(0.42f, prefs.initialAudioGain, 0.001f)
            assertFalse(prefs.historyEnabled)

            source.resetToSafeDefaults()
            assertEquals(UserPreferences(), source.preferences.first())
        }

    @Test
    fun `unknown or experimental stored values resolve safely to manual only and clamped gain`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    tempFolder.newFile("corrupt.preferences_pb")
                }
            dataStore.edit {
                it[UserPreferencesDataSource.Keys.AUTOMATION_LEVEL] = "FUTURE_AUTO_MODE"
                it[UserPreferencesDataSource.Keys.DEFAULT_PROFILE] = "UNKNOWN_PROFILE"
                it[UserPreferencesDataSource.Keys.INITIAL_AUDIO_GAIN] = 9.0f
            }
            val source = UserPreferencesDataSource(dataStore)

            val prefs = source.preferences.first()
            assertEquals(AutomationLevel.MANUAL_ONLY, prefs.automationLevel)
            assertEquals(GroundingProfile.STANDARD, prefs.defaultProfile)
            assertEquals(UserPreferences.MAX_AUDIO_GAIN, prefs.initialAudioGain, 0.001f)

            dataStore.edit {
                it[UserPreferencesDataSource.Keys.AUTOMATION_LEVEL] = AutomationLevel.AUTOMATIC_AMBIENT.name
            }
            assertEquals(AutomationLevel.MANUAL_ONLY, source.automationLevel.first())
        }

    @Test
    fun `legacy gain is ignored until a previewed level is stored`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    tempFolder.newFile("legacy_gain.preferences_pb")
                }
            dataStore.edit { it[UserPreferencesDataSource.Keys.UNPREVIEWED_AUDIO_GAIN] = 1f }
            val source = UserPreferencesDataSource(dataStore)

            assertEquals(
                UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN,
                source.preferences.first().initialAudioGain,
                0.001f,
            )
            source.setInitialAudioGain(0.40f)
            assertEquals(0.40f, source.preferences.first().initialAudioGain, 0.001f)
        }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects enabling experimental AUTOMATIC_AMBIENT`() =
        runTest {
            val dataStore =
                PreferenceDataStoreFactory.create(scope = backgroundScope) {
                    tempFolder.newFile("block_auto.preferences_pb")
                }
            val source = UserPreferencesDataSource(dataStore)
            source.setAutomationLevel(AutomationLevel.AUTOMATIC_AMBIENT)
        }
}
