package com.example.grounding.feature.settings

import app.cash.turbine.test
import com.example.grounding.core.database.HistorySnapshot
import com.example.grounding.core.database.LocalDataDeletion
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionWithFeedback
import com.example.grounding.core.model.UserPreferences
import com.example.grounding.core.preferences.UserPreferencesRepository
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.testing.FakeWallClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `saves gain only after a successful preview of the current level`() =
        runTest(testDispatcher) {
            val prefsRepo = FakeSettingsPreferencesRepository()
            val historyRepo = FakeSettingsHistoryRepository()
            val coordinator = FakeSettingsCoordinator()
            val viewModel =
                SettingsViewModel(prefsRepo, historyRepo, coordinator, FakeWallClock(), historyRepo.deletion)

            viewModel.uiState.test {
                awaitItem()

                viewModel.onAction(SettingsAction.DefaultProfileSelected(GroundingProfile.AMBIENT))
                viewModel.onAction(SettingsAction.InitialAudioGainChanged(0.45f))
                viewModel.onAction(SettingsAction.SilentFallbackToggled(true))
                viewModel.onAction(SettingsAction.HistoryEnabledToggled(false))
                viewModel.onAction(SettingsAction.SaveAudioGainClicked)
                advanceUntilIdle()

                val draft = expectMostRecentItem()
                assertEquals(GroundingProfile.AMBIENT, draft.defaultProfile)
                assertEquals(0.45f, draft.draftAudioGain)
                assertEquals(UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN, prefsRepo.state.value.initialAudioGain)
                assertTrue(draft.silentFallbackEnabled)
                assertFalse(draft.historyEnabled)

                viewModel.onAction(SettingsAction.PreviewAudioGainClicked)
                val blocked = coordinator.events.last() as InterventionEvent.PreviewAudioGain
                assertEquals(GroundingProfile.AMBIENT, blocked.profile)
                blocked.onFinished(false)
                viewModel.onAction(SettingsAction.SaveAudioGainClicked)
                advanceUntilIdle()
                assertFalse(expectMostRecentItem().canSaveAudioGain)
                assertEquals(UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN, prefsRepo.state.value.initialAudioGain)

                viewModel.onAction(SettingsAction.PreviewAudioGainClicked)
                (coordinator.events.last() as InterventionEvent.PreviewAudioGain).onFinished(true)
                advanceUntilIdle()
                assertTrue(expectMostRecentItem().canSaveAudioGain)

                viewModel.onAction(SettingsAction.InitialAudioGainChanged(0.50f))
                viewModel.onAction(SettingsAction.SaveAudioGainClicked)
                advanceUntilIdle()
                assertFalse(expectMostRecentItem().canSaveAudioGain)
                assertEquals(UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN, prefsRepo.state.value.initialAudioGain)

                viewModel.onAction(SettingsAction.PreviewAudioGainClicked)
                val played = coordinator.events.last() as InterventionEvent.PreviewAudioGain
                assertEquals(0.50f, played.gain)
                played.onFinished(true)
                viewModel.onAction(SettingsAction.SaveAudioGainClicked)
                advanceUntilIdle()
                val saved = expectMostRecentItem()
                assertNull(saved.draftAudioGain)
                assertEquals(0.50f, saved.initialAudioGain, 0.001f)
            }
        }

    @Test
    fun `confirming delete wipes local data and confirming withdraw stops monitoring and resets preferences`() =
        runTest(testDispatcher) {
            val prefsRepo = FakeSettingsPreferencesRepository()
            prefsRepo.state.value =
                UserPreferences(
                    silentFallbackEnabled = true,
                    defaultProfile = GroundingProfile.QUICK,
                )
            val historyRepo = FakeSettingsHistoryRepository()
            val coordinator = FakeSettingsCoordinator()
            val viewModel =
                SettingsViewModel(prefsRepo, historyRepo, coordinator, FakeWallClock(), historyRepo.deletion)

            viewModel.uiState.test {
                awaitItem()

                viewModel.onAction(SettingsAction.RequestDeleteAllDataClicked)
                advanceUntilIdle()
                assertEquals(SettingsConfirmationDialog.DELETE_ALL_DATA, expectMostRecentItem().activeDialog)

                viewModel.onAction(SettingsAction.ConfirmDeleteAllDataClicked)
                advanceUntilIdle()
                assertEquals(1, historyRepo.deleteAllLocalDataCalls)
                assertEquals(SettingsStatusBanner.DATA_DELETED, expectMostRecentItem().statusBanner)

                viewModel.onAction(SettingsAction.RequestWithdrawConsentClicked)
                advanceUntilIdle()
                assertEquals(SettingsConfirmationDialog.WITHDRAW_CONSENT, expectMostRecentItem().activeDialog)

                viewModel.onAction(SettingsAction.ConfirmWithdrawConsentClicked)
                advanceUntilIdle()
                assertEquals(listOf(InterventionEvent.MonitoringDisabled), coordinator.events)
                assertEquals(UserPreferences(), prefsRepo.state.value)
                assertEquals(SettingsStatusBanner.CONSENT_WITHDRAWN, expectMostRecentItem().statusBanner)
            }
        }

    @Test
    fun `user-initiated export generates JSON payload and clears it after completion`() =
        runTest(testDispatcher) {
            val prefsRepo = FakeSettingsPreferencesRepository()
            val historyRepo = FakeSettingsHistoryRepository()
            historyRepo.snapshot.value =
                HistorySnapshot(
                    sessions =
                        listOf(
                            SessionWithFeedback(
                                session =
                                    GroundingSessionRecord(
                                        id = "s-1",
                                        startedAtEpochMs = 1_000L,
                                        profile = GroundingProfile.STANDARD,
                                        initiationSource = InitiationSource.APP,
                                        usedHapticsOnly = false,
                                    ),
                            ),
                        ),
                )
            val viewModel =
                SettingsViewModel(
                    prefsRepo,
                    historyRepo,
                    FakeSettingsCoordinator(),
                    FakeWallClock(1_700_000_000_000L),
                    historyRepo.deletion,
                )

            viewModel.uiState.test {
                awaitItem()

                viewModel.onAction(SettingsAction.ExportHistoryClicked)
                advanceUntilIdle()
                val withJson = expectMostRecentItem()
                assertNotNull(withJson.pendingExportJson)
                assertTrue(withJson.pendingExportJson!!.contains("\"id\": \"s-1\""))

                viewModel.onAction(SettingsAction.ExportCompleted(success = true))
                advanceUntilIdle()
                val afterExport = expectMostRecentItem()
                assertNull(afterExport.pendingExportJson)
                assertEquals(SettingsStatusBanner.HISTORY_EXPORTED, afterExport.statusBanner)
            }
        }
}

private class FakeSettingsPreferencesRepository : UserPreferencesRepository {
    val state = MutableStateFlow(UserPreferences())
    override val preferences: Flow<UserPreferences> = state
    override val automationLevel: Flow<AutomationLevel> = state.map { it.automationLevel }

    override suspend fun setDefaultProfile(profile: GroundingProfile) {
        state.value = state.value.copy(defaultProfile = profile)
    }

    override suspend fun setAutomationLevel(level: AutomationLevel) {
        state.value = state.value.copy(automationLevel = level)
    }

    override suspend fun setSilentFallbackEnabled(enabled: Boolean) {
        state.value = state.value.copy(silentFallbackEnabled = enabled)
    }

    override suspend fun setInitialAudioGain(gain: Float) {
        state.value = state.value.copy(initialAudioGain = gain)
    }

    override suspend fun setHistoryEnabled(enabled: Boolean) {
        state.value = state.value.copy(historyEnabled = enabled)
    }

    override suspend fun resetToSafeDefaults() {
        state.value = UserPreferences()
    }
}

private class FakeSettingsHistoryRepository : LocalHistoryRepository {
    val snapshot = MutableStateFlow(HistorySnapshot())
    var deleteAllLocalDataCalls: Int = 0
    val deletion = LocalDataDeletion {
        deleteAllLocalData()
        true
    }

    override fun observeHistory(): Flow<HistorySnapshot> = snapshot

    override fun observeRecentSafetyEvents(limit: Int): Flow<List<SafetyEventRecord>> = MutableStateFlow(emptyList())

    override fun observeProfileConfigs(): Flow<List<InterventionProfileConfig>> = MutableStateFlow(emptyList())

    override suspend fun recordSessionStarted(session: GroundingSessionRecord) = Unit

    override suspend fun recordSessionEnded(
        sessionId: String,
        endedAtEpochMs: Long,
        endReason: SessionEndReason,
    ) = Unit

    override suspend fun recordFeedback(feedback: SessionFeedbackRecord) = Unit

    override suspend fun recordSafetyEvent(event: SafetyEventRecord) = Unit

    override suspend fun saveProfileConfig(config: InterventionProfileConfig) = Unit

    override suspend fun deleteSession(sessionId: String) = Unit

    override suspend fun deleteAllHistory() = Unit

    override suspend fun deleteAllLocalData() {
        deleteAllLocalDataCalls++
        snapshot.value = HistorySnapshot()
    }

    override suspend fun pruneOldSafetyEvents(cutoffEpochMs: Long) = Unit
}

private class FakeSettingsCoordinator : InterventionCoordinator {
    override val state = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val activeOutput = MutableStateFlow<AllowedOutput?>(null)
    override val lastBlockReason = MutableStateFlow<BlockReason?>(null)
    val events = mutableListOf<InterventionEvent>()

    override fun dispatch(event: InterventionEvent) {
        events += event
    }
}
