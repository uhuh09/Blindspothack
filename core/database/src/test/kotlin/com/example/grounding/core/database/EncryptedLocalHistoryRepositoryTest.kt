package com.example.grounding.core.database

import com.example.grounding.core.database.crypto.AesGcmFieldCipher
import com.example.grounding.core.database.dao.GroundingSessionDao
import com.example.grounding.core.database.dao.InterventionProfileDao
import com.example.grounding.core.database.dao.SafetyEventDao
import com.example.grounding.core.database.dao.SessionFeedbackDao
import com.example.grounding.core.database.entity.GroundingSessionEntity
import com.example.grounding.core.database.entity.InterventionProfileEntity
import com.example.grounding.core.database.entity.SafetyEventEntity
import com.example.grounding.core.database.entity.SessionFeedbackEntity
import com.example.grounding.core.database.entity.SessionWithFeedbackRow
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventKind
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import javax.crypto.KeyGenerator

class EncryptedLocalHistoryRepositoryTest {
    private val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private val cipher = AesGcmFieldCipher { key }

    @Test
    fun `encrypts session and feedback payloads at rest and round-trips through observeHistory`() =
        runTest {
            val fixture = FakeDatabaseFixture()
            val repo = fixture.createRepository(cipher)

            val session =
                GroundingSessionRecord(
                    id = "s-1",
                    startedAtEpochMs = 1_700_000_000_000L,
                    profile = GroundingProfile.GENTLE,
                    initiationSource = InitiationSource.APP,
                    usedHapticsOnly = false,
                )
            repo.recordSessionStarted(session)
            repo.recordSessionEnded("s-1", 1_700_000_120_000L, SessionEndReason.COMPLETED)
            repo.recordFeedback(
                SessionFeedbackRecord(
                    sessionId = "s-1",
                    recordedAtEpochMs = 1_700_000_125_000L,
                    outcome = SessionOutcome.MORE_CONNECTED,
                    triggerRelevance = TriggerRelevance.NEEDED,
                ),
            )

            // Stored bytes must not expose plaintext enum names.
            val rawSession = fixture.sessionDao.findById("s-1")!!
            val rawSessionText = String(rawSession.encryptedPayload, StandardCharsets.ISO_8859_1)
            assertFalse(rawSessionText.contains("GENTLE"))
            assertFalse(rawSessionText.contains("COMPLETED"))

            val rawFeedback = fixture.feedbackStore.value["s-1"]!!
            val rawFeedbackText = String(rawFeedback.encryptedPayload, StandardCharsets.ISO_8859_1)
            assertFalse(rawFeedbackText.contains("MORE_CONNECTED"))
            assertFalse(rawFeedbackText.contains("NEEDED"))

            val snapshot = repo.observeHistory().first()
            assertEquals(0, snapshot.unreadableRecordCount)
            assertEquals(1, snapshot.sessions.size)
            val item = snapshot.sessions.single()
            assertEquals(GroundingProfile.GENTLE, item.session.profile)
            assertEquals(1_700_000_120_000L, item.session.endedAtEpochMs)
            assertEquals(SessionEndReason.COMPLETED, item.session.endReason)
            assertEquals(SessionOutcome.MORE_CONNECTED, item.feedback?.outcome)
            assertEquals(TriggerRelevance.NEEDED, item.feedback?.triggerRelevance)
        }

    @Test
    fun `ignores feedback when parent session does not exist`() =
        runTest {
            val fixture = FakeDatabaseFixture()
            val repo = fixture.createRepository(cipher)

            repo.recordFeedback(
                SessionFeedbackRecord(
                    sessionId = "missing-session",
                    recordedAtEpochMs = 1_700_000_000_000L,
                    outcome = SessionOutcome.ABOUT_THE_SAME,
                ),
            )

            assertTrue(fixture.feedbackStore.value.isEmpty())
        }

    @Test
    fun `surfaces unreadable rows explicitly instead of crashing or fabricating values`() =
        runTest {
            val fixture = FakeDatabaseFixture()
            val repo = fixture.createRepository(cipher)

            repo.recordSessionStarted(
                GroundingSessionRecord(
                    id = "s-good",
                    startedAtEpochMs = 2_000L,
                    profile = GroundingProfile.STANDARD,
                    initiationSource = InitiationSource.APP,
                    usedHapticsOnly = false,
                ),
            )
            // Inject a corrupted row directly into the DAO.
            fixture.sessionDao.upsert(
                GroundingSessionEntity(
                    id = "s-bad",
                    startedAtEpochMs = 1_000L,
                    encryptedPayload = ByteArray(48) { 0x01 },
                ),
            )

            val snapshot = repo.observeHistory().first()
            assertEquals(1, snapshot.sessions.size)
            assertEquals("s-good", snapshot.sessions.single().session.id)
            assertEquals(1, snapshot.unreadableRecordCount)
        }

    @Test
    fun `deleteSession cascades feedback and deleteAllLocalData wipes all tables`() =
        runTest {
            val fixture = FakeDatabaseFixture()
            val repo = fixture.createRepository(cipher)

            repo.recordSessionStarted(
                GroundingSessionRecord(
                    id = "s-1",
                    startedAtEpochMs = 1_000L,
                    profile = GroundingProfile.STANDARD,
                    initiationSource = InitiationSource.APP,
                    usedHapticsOnly = false,
                ),
            )
            repo.recordFeedback(
                SessionFeedbackRecord(
                    sessionId = "s-1",
                    recordedAtEpochMs = 1_100L,
                    outcome = SessionOutcome.NOT_SURE,
                ),
            )
            repo.recordSessionStarted(
                GroundingSessionRecord(
                    id = "s-2",
                    startedAtEpochMs = 2_000L,
                    profile = GroundingProfile.SILENT,
                    initiationSource = InitiationSource.QUICK_SETTINGS_TILE,
                    usedHapticsOnly = true,
                ),
            )
            repo.recordSafetyEvent(
                SafetyEventRecord(
                    id = "e-1",
                    recordedAtEpochMs = 1_500L,
                    kind = SafetyEventKind.BLOCKED_INTERVENTION,
                    profile = GroundingProfile.STANDARD,
                    initiationSource = InitiationSource.APP,
                    reasonCode = "UNSAFE_ROUTE",
                ),
            )
            repo.saveProfileConfig(InterventionProfileConfig(GroundingProfile.GENTLE, audioGain = 0.5f))

            repo.deleteSession("s-1")
            assertNull(fixture.feedbackStore.value["s-1"])
            assertEquals(listOf("s-2"), repo.observeHistory().first().sessions.map { it.session.id })

            repo.deleteAllHistory()
            assertTrue(repo.observeHistory().first().sessions.isEmpty())
            assertTrue(repo.observeRecentSafetyEvents().first().isEmpty())
            assertEquals(1, repo.observeProfileConfigs().first().size)

            repo.deleteAllLocalData()
            assertTrue(repo.observeProfileConfigs().first().isEmpty())
        }

    @Test
    fun `pruneOldSafetyEvents deletes only stale audit events and preserves session history`() =
        runTest {
            val fixture = FakeDatabaseFixture()
            val repo = fixture.createRepository(cipher)

            repo.recordSessionStarted(
                GroundingSessionRecord(
                    id = "s-old",
                    startedAtEpochMs = 100L,
                    profile = GroundingProfile.QUICK,
                    initiationSource = InitiationSource.APP,
                    usedHapticsOnly = false,
                ),
            )
            repo.recordSafetyEvent(
                SafetyEventRecord(
                    id = "e-old",
                    recordedAtEpochMs = 100L,
                    kind = SafetyEventKind.ROUTE_LOST,
                    profile = GroundingProfile.STANDARD,
                    initiationSource = InitiationSource.APP,
                    reasonCode = "ROUTE_LOST",
                ),
            )
            repo.recordSafetyEvent(
                SafetyEventRecord(
                    id = "e-new",
                    recordedAtEpochMs = 5_000L,
                    kind = SafetyEventKind.BLOCKED_INTERVENTION,
                    profile = GroundingProfile.STANDARD,
                    initiationSource = InitiationSource.APP,
                    reasonCode = "ACTIVE_CALL",
                ),
            )

            repo.pruneOldSafetyEvents(cutoffEpochMs = 1_000L)

            assertEquals(listOf("e-new"), repo.observeRecentSafetyEvents().first().map { it.id })
            // Session history is user-controlled and never auto-deleted (rule #25).
            assertEquals(listOf("s-old"), repo.observeHistory().first().sessions.map { it.session.id })
        }
}

private class FakeDatabaseFixture {
    val sessionStore = MutableStateFlow<Map<String, GroundingSessionEntity>>(emptyMap())
    val feedbackStore = MutableStateFlow<Map<String, SessionFeedbackEntity>>(emptyMap())
    val profileStore = MutableStateFlow<Map<String, InterventionProfileEntity>>(emptyMap())
    val safetyStore = MutableStateFlow<Map<String, SafetyEventEntity>>(emptyMap())

    val sessionDao =
        object : GroundingSessionDao {
            override suspend fun upsert(session: GroundingSessionEntity) {
                sessionStore.value = sessionStore.value + (session.id to session)
            }

            override suspend fun findById(id: String): GroundingSessionEntity? = sessionStore.value[id]

            override fun observeAllWithFeedback(): Flow<List<SessionWithFeedbackRow>> =
                sessionStore.map { sessions ->
                    val feedbacks = feedbackStore.value
                    sessions.values
                        .sortedByDescending { it.startedAtEpochMs }
                        .map { SessionWithFeedbackRow(it, feedbacks[it.id]) }
                }

            override suspend fun deleteById(id: String) {
                sessionStore.value = sessionStore.value - id
                // Mirror ON DELETE CASCADE.
                feedbackStore.value = feedbackStore.value - id
            }

            override suspend fun deleteAll() {
                sessionStore.value = emptyMap()
                feedbackStore.value = emptyMap()
            }
        }

    val feedbackDao =
        object : SessionFeedbackDao {
            override suspend fun upsert(feedback: SessionFeedbackEntity) {
                feedbackStore.value = feedbackStore.value + (feedback.sessionId to feedback)
            }

            override suspend fun deleteAll() {
                feedbackStore.value = emptyMap()
            }
        }

    val profileDao =
        object : InterventionProfileDao {
            override suspend fun upsert(profile: InterventionProfileEntity) {
                profileStore.value = profileStore.value + (profile.profileName to profile)
            }

            override fun observeAll(): Flow<List<InterventionProfileEntity>> = profileStore.map { it.values.toList() }

            override suspend fun deleteAll() {
                profileStore.value = emptyMap()
            }
        }

    val safetyEventDao =
        object : SafetyEventDao {
            override suspend fun insert(event: SafetyEventEntity) {
                safetyStore.value = safetyStore.value + (event.id to event)
            }

            override fun observeRecent(limit: Int): Flow<List<SafetyEventEntity>> =
                safetyStore.map { map ->
                    map.values.sortedByDescending { it.recordedAtEpochMs }.take(limit)
                }

            override suspend fun deleteOlderThan(cutoffEpochMs: Long) {
                safetyStore.value = safetyStore.value.filterValues { it.recordedAtEpochMs >= cutoffEpochMs }
            }

            override suspend fun deleteAll() {
                safetyStore.value = emptyMap()
            }
        }

    fun createRepository(cipher: AesGcmFieldCipher): EncryptedLocalHistoryRepository =
        EncryptedLocalHistoryRepository(
            sessionDao = sessionDao,
            feedbackDao = feedbackDao,
            profileDao = profileDao,
            safetyEventDao = safetyEventDao,
            cipher = cipher,
            runInTransaction = { block -> block() },
        )
}
