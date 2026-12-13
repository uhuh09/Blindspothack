package com.example.grounding.app.service

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.grounding.core.database.HistorySnapshot
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.core.preferences.UserPreferencesDataSource
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.testing.FakeWallClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SessionHistoryRecorderTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `records session start, end, route loss safety event, and feedback in strict FIFO order`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val repo = RecordingHistoryRepository()
            val clock = FakeWallClock(1_700_000_000_000L)
            var nextEventId = 0
            val recorder =
                SessionHistoryRecorder(
                    historyRepository = repo,
                    wallClock = clock,
                    isHistoryEnabled = { true },
                    ioDispatcher = dispatcher,
                    idGenerator = { "ev-${++nextEventId}" },
                )
            recorder.start(backgroundScope)

            recorder.onInterventionBlocked(
                profile = GroundingProfile.STANDARD,
                initiationSource = InitiationSource.APP,
                reason = BlockReason.UNSAFE_ROUTE,
            )
            clock.advanceBy(1_000L)
            recorder.onSessionStarted(
                sessionId = "s-1",
                profile = GroundingProfile.GENTLE,
                initiationSource = InitiationSource.APP,
                output = AllowedOutput.AUDIO,
            )
            clock.advanceBy(45_000L)
            recorder.onSessionEnded(
                sessionId = "s-1",
                profile = GroundingProfile.GENTLE,
                initiationSource = InitiationSource.APP,
                endReason = SessionEndReason.ROUTE_LOST,
            )
            clock.advanceBy(2_000L)
            recorder.onOutcomeSubmitted(
                sessionId = "s-1",
                outcome = SessionOutcome.MORE_CONNECTED,
                triggerRelevance = TriggerRelevance.UNKNOWN,
            )

            runCurrent()

            assertEquals(
                listOf(
                    "safety:BLOCKED_INTERVENTION:UNSAFE_ROUTE",
                    "start:s-1:GENTLE:haptics=false",
                    "end:s-1:ROUTE_LOST",
                    "safety:ROUTE_LOST:ROUTE_LOST",
                    "feedback:s-1:MORE_CONNECTED:UNKNOWN",
                ),
                repo.events,
            )
        }
    }

    @Test
    fun `does not persist history when historyEnabled is false`() {
        val dispatcher = StandardTestDispatcher()
        runTest(dispatcher) {
            val repo = RecordingHistoryRepository()
            val clock = FakeWallClock(1_700_000_000_000L)
            val recorder =
                SessionHistoryRecorder(
                    historyRepository = repo,
                    wallClock = clock,
                    isHistoryEnabled = { false },
                    ioDispatcher = dispatcher,
                )
            recorder.start(backgroundScope)

            recorder.onInterventionBlocked(GroundingProfile.STANDARD, InitiationSource.APP, BlockReason.UNSAFE_ROUTE)
            recorder.onSessionStarted("s-1", GroundingProfile.STANDARD, InitiationSource.APP, AllowedOutput.AUDIO)
            recorder.onOutcomeSubmitted("s-1", SessionOutcome.MORE_CONNECTED, TriggerRelevance.UNKNOWN)

            runCurrent()

            assertTrue(repo.events.isEmpty())
        }
    }

    @Test
    fun `cold start does not record before the saved history opt out is loaded`() = runTest {
        val dataStore = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            tempFolder.root.resolve("history.preferences_pb")
        }
        val preferences = UserPreferencesDataSource(dataStore)
        preferences.setHistoryEnabled(false)
        val cache = PreferencesRuntimeCache(preferences)
        val repo = RecordingHistoryRepository()
        val recorder = SessionHistoryRecorder(
            historyRepository = repo,
            wallClock = FakeWallClock(),
            isHistoryEnabled = { cache.isHistoryEnabled },
            ioDispatcher = StandardTestDispatcher(testScheduler),
        )
        cache.start(backgroundScope)
        recorder.start(backgroundScope)

        assertFalse(cache.isHistoryEnabled)
        recorder.onSessionStarted(
            sessionId = "cold",
            profile = GroundingProfile.STANDARD,
            initiationSource = InitiationSource.QUICK_SETTINGS_TILE,
            output = AllowedOutput.AUDIO,
        )
        runCurrent()
        assertFalse(cache.isHistoryEnabled)
        recorder.onSessionStarted("disabled", GroundingProfile.STANDARD, InitiationSource.APP, AllowedOutput.AUDIO)
        runCurrent()
        assertTrue(repo.events.isEmpty())

        preferences.setHistoryEnabled(true)
        runCurrent()
        assertTrue(cache.isHistoryEnabled)
        recorder.onSessionStarted("enabled", GroundingProfile.STANDARD, InitiationSource.APP, AllowedOutput.AUDIO)
        runCurrent()
        assertEquals(listOf("start:enabled:STANDARD:haptics=false"), repo.events)
    }

    @Test
    fun `full deletion waits for writes already in flight or queued`() = runTest {
        val allowStartWrite = CompletableDeferred<Unit>()
        val repo = RecordingHistoryRepository(beforeStart = { allowStartWrite.await() })
        val recorder = SessionHistoryRecorder(repo, FakeWallClock(), { true }, StandardTestDispatcher(testScheduler))
        recorder.start(backgroundScope)
        recorder.onSessionStarted("started", GroundingProfile.STANDARD, InitiationSource.APP, AllowedOutput.AUDIO)
        runCurrent()
        recorder.onInterventionBlocked(GroundingProfile.STANDARD, InitiationSource.APP, BlockReason.UNSAFE_ROUTE)
        val deletion = async { recorder.deleteAllLocalData() }
        runCurrent()
        assertFalse(deletion.isCompleted)

        allowStartWrite.complete(Unit)
        assertTrue(deletion.await())
        assertEquals(
            listOf("start:started:STANDARD:haptics=false", "safety:BLOCKED_INTERVENTION:UNSAFE_ROUTE", "delete"),
            repo.events,
        )
    }

    @Test
    fun `write and deletion failures leave the recorder available for later commands`() = runTest {
        var failures = 0
        val repo = RecordingHistoryRepository(
            beforeStart = { throw IOException("write failed") },
            beforeDelete = { throw IOException("delete failed") },
        )
        val recorder = SessionHistoryRecorder(
            historyRepository = repo,
            wallClock = FakeWallClock(),
            isHistoryEnabled = { true },
            ioDispatcher = StandardTestDispatcher(testScheduler),
            reportWriteFailure = { failures++ },
        )
        recorder.start(backgroundScope)
        recorder.onSessionStarted("failed", GroundingProfile.STANDARD, InitiationSource.APP, AllowedOutput.AUDIO)
        assertFalse(recorder.deleteAllLocalData())
        recorder.onInterventionBlocked(GroundingProfile.STANDARD, InitiationSource.APP, BlockReason.UNSAFE_ROUTE)
        runCurrent()

        assertEquals(2, failures)
        assertEquals(listOf("safety:BLOCKED_INTERVENTION:UNSAFE_ROUTE"), repo.events)
    }
}

private class RecordingHistoryRepository(
    private val beforeStart: suspend () -> Unit = {},
    private val beforeDelete: suspend () -> Unit = {},
) : LocalHistoryRepository {
    val events = mutableListOf<String>()

    override fun observeHistory(): Flow<HistorySnapshot> = emptyFlow()

    override fun observeRecentSafetyEvents(limit: Int): Flow<List<SafetyEventRecord>> = emptyFlow()

    override fun observeProfileConfigs(): Flow<List<InterventionProfileConfig>> = emptyFlow()

    override suspend fun recordSessionStarted(session: GroundingSessionRecord) {
        beforeStart()
        events += "start:${session.id}:${session.profile}:haptics=${session.usedHapticsOnly}"
    }

    override suspend fun recordSessionEnded(
        sessionId: String,
        endedAtEpochMs: Long,
        endReason: SessionEndReason,
    ) {
        events += "end:$sessionId:$endReason"
    }

    override suspend fun recordFeedback(feedback: SessionFeedbackRecord) {
        events += "feedback:${feedback.sessionId}:${feedback.outcome}:${feedback.triggerRelevance}"
    }

    override suspend fun recordSafetyEvent(event: SafetyEventRecord) {
        events += "safety:${event.kind}:${event.reasonCode}"
    }

    override suspend fun saveProfileConfig(config: InterventionProfileConfig) = Unit

    override suspend fun deleteSession(sessionId: String) = Unit

    override suspend fun deleteAllHistory() = Unit

    override suspend fun deleteAllLocalData() {
        beforeDelete()
        events += "delete"
    }

    override suspend fun pruneOldSafetyEvents(cutoffEpochMs: Long) = Unit
}
