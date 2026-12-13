package com.example.grounding.core.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

@Entity(
    tableName = "session_feedback",
    foreignKeys = [
        ForeignKey(
            entity = GroundingSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SessionFeedbackEntity(
    @PrimaryKey val sessionId: String,
    val recordedAtEpochMs: Long,
    /** AES-256-GCM encrypted feedback payload bound to `session_feedback:<sessionId>:payload` (ADR 0006). */
    val encryptedPayload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SessionFeedbackEntity) return false
        return sessionId == other.sessionId &&
            recordedAtEpochMs == other.recordedAtEpochMs &&
            encryptedPayload.contentEquals(other.encryptedPayload)
    }

    override fun hashCode(): Int {
        var result = sessionId.hashCode()
        result = 31 * result + recordedAtEpochMs.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        return result
    }
}
