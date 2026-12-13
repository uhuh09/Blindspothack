package com.example.grounding.core.database

import androidx.room.withTransaction
import com.example.grounding.core.database.crypto.FeedbackPayload
import com.example.grounding.core.database.crypto.FieldCipher
import com.example.grounding.core.database.crypto.FieldDecryptionException
import com.example.grounding.core.database.crypto.PayloadCodec
import com.example.grounding.core.database.crypto.SafetyEventPayload
import com.example.grounding.core.database.crypto.SessionPayload
import com.example.grounding.core.database.dao.GroundingSessionDao
import com.example.grounding.core.database.dao.InterventionProfileDao
import com.example.grounding.core.database.dao.SafetyEventDao
import com.example.grounding.core.database.dao.SessionFeedbackDao
import com.example.grounding.core.database.entity.GroundingSessionEntity
import com.example.grounding.core.database.entity.InterventionProfileEntity
import com.example.grounding.core.database.entity.SafetyEventEntity
import com.example.grounding.core.database.entity.SessionFeedbackEntity
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionWithFeedback
import com.example.grounding.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets

/**
 * Room-backed [LocalHistoryRepository] encrypting every sensitive record payload with
 * [FieldCipher] and row-bound AAD before persistence (ADR 0006, docs/safety-and-privacy.md #22).
 */
class EncryptedLocalHistoryRepository(
    private val sessionDao: GroundingSessionDao,
    private val feedbackDao: SessionFeedbackDao,
    private val profileDao: InterventionProfileDao,
    private val safetyEventDao: SafetyEventDao,
    private val cipher: FieldCipher,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit,
) : LocalHistoryRepository {
    constructor(
        database: GroundingDatabase,
        cipher: FieldCipher,
    ) : this(
        sessionDao = database.groundingSessionDao(),
        feedbackDao = database.sessionFeedbackDao(),
        profileDao = database.interventionProfileDao(),
        safetyEventDao = database.safetyEventDao(),
        cipher = cipher,
        runInTransaction = { block -> database.withTransaction { block() } },
    )

    override fun observeHistory(): Flow<HistorySnapshot> =
        sessionDao.observeAllWithFeedback().map { rows ->
            var unreadableCount = 0
            val sessions =
                buildList {
                    for (row in rows) {
                        val sessionRecord = decryptSession(row.session)
                        if (sessionRecord == null) {
                            unreadableCount++
                            continue
                        }
                        val feedbackRecord =
                            if (row.feedback != null) {
                                val decoded = decryptFeedback(row.feedback)
                                if (decoded == null) {
                                    unreadableCount++
                                }
                                decoded
                            } else {
                                null
                            }
                        add(SessionWithFeedback(session = sessionRecord, feedback = feedbackRecord))
                    }
                }
            HistorySnapshot(sessions = sessions, unreadableRecordCount = unreadableCount)
        }

    override fun observeRecentSafetyEvents(limit: Int): Flow<List<SafetyEventRecord>> {
        require(limit > 0) { "limit must be positive" }
        return safetyEventDao.observeRecent(limit).map { entities ->
            entities.mapNotNull { entity -> decryptSafetyEvent(entity) }
        }
    }

    override fun observeProfileConfigs(): Flow<List<InterventionProfileConfig>> =
        profileDao.observeAll().map { entities ->
            entities.mapNotNull { entity ->
                val profile =
                    GroundingProfile.entries.firstOrNull { it.name == entity.profileName }
                        ?: return@mapNotNull null
                val gain =
                    if (entity.audioGain.isNaN() || entity.audioGain.isInfinite()) {
                        UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN
                    } else {
                        entity.audioGain.coerceIn(UserPreferences.MIN_AUDIO_GAIN, UserPreferences.MAX_AUDIO_GAIN)
                    }
                InterventionProfileConfig(
                    profile = profile,
                    enabled = entity.enabled,
                    audioGain = gain,
                    preferHaptics = entity.preferHaptics,
                )
            }
        }

    override suspend fun recordSessionStarted(session: GroundingSessionRecord) {
        val payload =
            SessionPayload(
                endedAtEpochMs = session.endedAtEpochMs,
                profile = session.profile,
                initiationSource = session.initiationSource,
                usedHapticsOnly = session.usedHapticsOnly,
                endReason = session.endReason,
            )
        val encrypted = cipher.encrypt(PayloadCodec.encodeSession(payload), sessionAad(session.id))
        sessionDao.upsert(
            GroundingSessionEntity(
                id = session.id,
                startedAtEpochMs = session.startedAtEpochMs,
                encryptedPayload = encrypted,
            ),
        )
    }

    override suspend fun recordSessionEnded(
        sessionId: String,
        endedAtEpochMs: Long,
        endReason: SessionEndReason,
    ) {
        runInTransaction {
            val existing = sessionDao.findById(sessionId) ?: return@runInTransaction
            val current = decryptSession(existing) ?: return@runInTransaction
            val updatedPayload =
                SessionPayload(
                    endedAtEpochMs = endedAtEpochMs,
                    profile = current.profile,
                    initiationSource = current.initiationSource,
                    usedHapticsOnly = current.usedHapticsOnly,
                    endReason = endReason,
                )
            val encrypted = cipher.encrypt(PayloadCodec.encodeSession(updatedPayload), sessionAad(sessionId))
            sessionDao.upsert(existing.copy(encryptedPayload = encrypted))
        }
    }

    override suspend fun recordFeedback(feedback: SessionFeedbackRecord) {
        runInTransaction {
            // Only attach feedback if the parent session exists (e.g. history was enabled when it ran).
            sessionDao.findById(feedback.sessionId) ?: return@runInTransaction
            val payload =
                FeedbackPayload(
                    outcome = feedback.outcome,
                    triggerRelevance = feedback.triggerRelevance,
                )
            val encrypted = cipher.encrypt(PayloadCodec.encodeFeedback(payload), feedbackAad(feedback.sessionId))
            feedbackDao.upsert(
                SessionFeedbackEntity(
                    sessionId = feedback.sessionId,
                    recordedAtEpochMs = feedback.recordedAtEpochMs,
                    encryptedPayload = encrypted,
                ),
            )
        }
    }

    override suspend fun recordSafetyEvent(event: SafetyEventRecord) {
        val payload =
            SafetyEventPayload(
                kind = event.kind,
                profile = event.profile,
                initiationSource = event.initiationSource,
                reasonCode = event.reasonCode,
            )
        val encrypted = cipher.encrypt(PayloadCodec.encodeSafetyEvent(payload), safetyEventAad(event.id))
        safetyEventDao.insert(
            SafetyEventEntity(
                id = event.id,
                recordedAtEpochMs = event.recordedAtEpochMs,
                encryptedPayload = encrypted,
            ),
        )
    }

    override suspend fun saveProfileConfig(config: InterventionProfileConfig) {
        profileDao.upsert(
            InterventionProfileEntity(
                profileName = config.profile.name,
                enabled = config.enabled,
                audioGain = config.audioGain,
                preferHaptics = config.preferHaptics,
            ),
        )
    }

    override suspend fun deleteSession(sessionId: String) {
        sessionDao.deleteById(sessionId)
    }

    override suspend fun deleteAllHistory() {
        runInTransaction {
            feedbackDao.deleteAll()
            sessionDao.deleteAll()
            safetyEventDao.deleteAll()
        }
    }

    override suspend fun deleteAllLocalData() {
        runInTransaction {
            feedbackDao.deleteAll()
            sessionDao.deleteAll()
            safetyEventDao.deleteAll()
            profileDao.deleteAll()
        }
    }

    override suspend fun pruneOldSafetyEvents(cutoffEpochMs: Long) {
        safetyEventDao.deleteOlderThan(cutoffEpochMs)
    }

    private fun decryptSession(entity: GroundingSessionEntity): GroundingSessionRecord? =
        try {
            val plaintext = cipher.decrypt(entity.encryptedPayload, sessionAad(entity.id))
            val payload = PayloadCodec.decodeSession(plaintext)
            GroundingSessionRecord(
                id = entity.id,
                startedAtEpochMs = entity.startedAtEpochMs,
                endedAtEpochMs = payload.endedAtEpochMs,
                profile = payload.profile,
                initiationSource = payload.initiationSource,
                usedHapticsOnly = payload.usedHapticsOnly,
                endReason = payload.endReason,
            )
        } catch (_: FieldDecryptionException) {
            null
        }

    private fun decryptFeedback(entity: SessionFeedbackEntity): SessionFeedbackRecord? =
        try {
            val plaintext = cipher.decrypt(entity.encryptedPayload, feedbackAad(entity.sessionId))
            val payload = PayloadCodec.decodeFeedback(plaintext)
            SessionFeedbackRecord(
                sessionId = entity.sessionId,
                recordedAtEpochMs = entity.recordedAtEpochMs,
                outcome = payload.outcome,
                triggerRelevance = payload.triggerRelevance,
            )
        } catch (_: FieldDecryptionException) {
            null
        }

    private fun decryptSafetyEvent(entity: SafetyEventEntity): SafetyEventRecord? =
        try {
            val plaintext = cipher.decrypt(entity.encryptedPayload, safetyEventAad(entity.id))
            val payload = PayloadCodec.decodeSafetyEvent(plaintext)
            SafetyEventRecord(
                id = entity.id,
                recordedAtEpochMs = entity.recordedAtEpochMs,
                kind = payload.kind,
                profile = payload.profile,
                initiationSource = payload.initiationSource,
                reasonCode = payload.reasonCode,
            )
        } catch (_: FieldDecryptionException) {
            null
        }

    companion object {
        private fun sessionAad(id: String): ByteArray =
            "grounding_session:$id:payload".toByteArray(StandardCharsets.UTF_8)

        private fun feedbackAad(sessionId: String): ByteArray =
            "session_feedback:$sessionId:payload".toByteArray(StandardCharsets.UTF_8)

        private fun safetyEventAad(id: String): ByteArray =
            "safety_event:$id:payload".toByteArray(StandardCharsets.UTF_8)
    }
}
