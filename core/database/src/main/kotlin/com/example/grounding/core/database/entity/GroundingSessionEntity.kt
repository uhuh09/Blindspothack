package com.example.grounding.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "grounding_session",
    indices = [Index(value = ["startedAtEpochMs"])],
)
data class GroundingSessionEntity(
    @PrimaryKey val id: String,
    /** Wall-clock start time for ordering and user-facing history only. */
    val startedAtEpochMs: Long,
    /** AES-256-GCM encrypted session payload bound to `grounding_session:<id>:payload` (ADR 0006). */
    val encryptedPayload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is GroundingSessionEntity) return false
        return id == other.id &&
            startedAtEpochMs == other.startedAtEpochMs &&
            encryptedPayload.contentEquals(other.encryptedPayload)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + startedAtEpochMs.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        return result
    }
}
