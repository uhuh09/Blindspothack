package com.example.grounding.core.database

import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InterventionProfileConfig
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionWithFeedback
import kotlinx.coroutines.flow.Flow

/** Snapshot of decrypted local session history, surfacing any unreadable rows explicitly. */
data class HistorySnapshot(
    val sessions: List<SessionWithFeedback> = emptyList(),
    val unreadableRecordCount: Int = 0,
)

/** Orders full local deletion with the runtime's pending history writes. */
fun interface LocalDataDeletion {
    suspend fun deleteAllLocalData(): Boolean
}

/**
 * Local encrypted persistence contract for sessions, feedback, profile overrides, and safety events
 * (architecture spec §14, ADR 0006).
 */
interface LocalHistoryRepository {
    fun observeHistory(): Flow<HistorySnapshot>

    fun observeRecentSafetyEvents(limit: Int = DEFAULT_SAFETY_EVENT_LIMIT): Flow<List<SafetyEventRecord>>

    fun observeProfileConfigs(): Flow<List<InterventionProfileConfig>>

    suspend fun recordSessionStarted(session: GroundingSessionRecord)

    suspend fun recordSessionEnded(
        sessionId: String,
        endedAtEpochMs: Long,
        endReason: SessionEndReason,
    )

    suspend fun recordFeedback(feedback: SessionFeedbackRecord)

    suspend fun recordSafetyEvent(event: SafetyEventRecord)

    suspend fun saveProfileConfig(config: InterventionProfileConfig)

    suspend fun deleteSession(sessionId: String)

    /** Deletes all encrypted history records (sessions, feedback, safety events). */
    suspend fun deleteAllHistory()

    /** Deletes all local database records including profile overrides (rule #24). */
    suspend fun deleteAllLocalData()

    /** Prunes old safety audit events; user session history is never auto-deleted (rule #25). */
    suspend fun pruneOldSafetyEvents(cutoffEpochMs: Long)

    companion object {
        const val DEFAULT_SAFETY_EVENT_LIMIT: Int = 20

        /** Provisional retention for derived/audit records; session history is user-controlled (spec §14). */
        const val PROVISIONAL_DERIVED_RETENTION_DAYS: Long = 30L
        const val PROVISIONAL_DERIVED_RETENTION_MS: Long =
            PROVISIONAL_DERIVED_RETENTION_DAYS * 24L * 60L * 60L * 1_000L
    }
}
