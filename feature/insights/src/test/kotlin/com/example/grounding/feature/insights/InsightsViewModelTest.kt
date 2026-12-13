package com.example.grounding.feature.insights

import app.cash.turbine.test
import com.example.grounding.core.database.HistorySnapshot
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.SessionWithFeedback
import com.example.grounding.core.model.UserPreferences
import com.example.grounding.core.preferences.UserPreferencesRepository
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModelTest {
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
    fun `summarizes profile helpfulness without scores and deletes individual sessions`() =
        runTest(testDispatcher) {
            val historyRepo = FakeInsightsHistoryRepository()
            val prefsRepo = FakeInsightsPreferencesRepository()
            historyRepo.snapshot.value =
                HistorySnapshot(
                    sessions =
                        listOf(
                            SessionWithFeedback(
                                session =
                                    GroundingSessionRecord(
                                        id = "s-1",
                                        startedAtEpochMs = 2_000L,
                                        endedAtEpochMs = 62_000L,
                                        profile = GroundingProfile.GENTLE,
                                        initiationSource = InitiationSource.APP,
                                        usedHapticsOnly = false,
                                        endReason = SessionEndReason.COMPLETED,
                                    ),
                                feedback =
                                    SessionFeedbackRecord(
                                        sessionId = "s-1",
                                        recordedAtEpochMs = 63_000L,
                                        outcome = SessionOutcome.MORE_CONNECTED,
                                    ),
                            ),
                            SessionWithFeedback(
                                session =
                                    GroundingSessionRecord(
                                        id = "s-2",
                                        startedAtEpochMs = 1_000L,
                                        endedAtEpochMs = 30_000L,
                                        profile = GroundingProfile.STANDARD,
                                        initiationSource = InitiationSource.APP,
                                        usedHapticsOnly = false,
                                        endReason = SessionEndReason.USER_STOPPED,
                                    ),
                                feedback =
                                    SessionFeedbackRecord(
                                        sessionId = "s-2",
                                        recordedAtEpochMs = 31_000L,
                                        outcome = SessionOutcome.LESS_COMFORTABLE,
                                    ),
                            ),
                        ),
                )
            prefsRepo.state.value = UserPreferences(historyEnabled = false)

            val viewModel = InsightsViewModel(historyRepo, prefsRepo)

            viewModel.uiState.test {
                awaitItem()
                val loaded = awaitItem()
                assertFalse(loaded.historyEnabled)
                assertEquals(2, loaded.sessions.size)
                assertEquals(GroundingProfile.GENTLE, loaded.profileSummaries.first().profile)
                assertEquals(1, loaded.profileSummaries.first().moreConnectedCount)
                assertEquals(1, loaded.profileSummaries.last().lessComfortableCount)

                viewModel.onAction(InsightsAction.RemoveSessionClicked("s-1"))
                advanceUntilIdle()
                assertEquals(listOf("s-1"), historyRepo.deletedSessionIds)
            }
        }
}

private class FakeInsightsHistoryRepository : LocalHistoryRepository {
    val snapshot = MutableStateFlow(HistorySnapshot())
    val safetyEvents = MutableStateFlow<List<SafetyEventRecord>>(emptyList())
    val deletedSessionIds = mutableListOf<String>()

    override fun observeHistory(): Flow<HistorySnapshot> = snapshot

    override fun observeRecentSafetyEvents(limit: Int): Flow<List<SafetyEventRecord>> = safetyEvents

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

    override suspend fun deleteSession(sessionId: String) {
        deletedSessionIds += sessionId
    }

    override suspend fun deleteAllHistory() = Unit

    override suspend fun deleteAllLocalData() = Unit

    override suspend fun pruneOldSafetyEvents(cutoffEpochMs: Long) = Unit
}

private class FakeInsightsPreferencesRepository : UserPreferencesRepository {
    val state = MutableStateFlow(UserPreferences())
    override val preferences: Flow<UserPreferences> = state
    override val automationLevel: Flow<AutomationLevel> = state.map { it.automationLevel }

    override suspend fun setDefaultProfile(profile: GroundingProfile) = Unit

    override suspend fun setAutomationLevel(level: AutomationLevel) = Unit

    override suspend fun setSilentFallbackEnabled(enabled: Boolean) = Unit

    override suspend fun setInitialAudioGain(gain: Float) = Unit

    override suspend fun setHistoryEnabled(enabled: Boolean) = Unit

    override suspend fun resetToSafeDefaults() = Unit
}
