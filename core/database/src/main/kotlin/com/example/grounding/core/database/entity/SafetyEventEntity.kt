package com.example.grounding.core.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Blocked interventions and mid-session routing failures (architecture spec §14). */
@Entity(
    tableName = "safety_event",
    indices = [Index(value = ["recordedAtEpochMs"])],
)
data class SafetyEventEntity(
    @PrimaryKey val id: String,
    val recordedAtEpochMs: Long,
    /** AES-256-GCM encrypted safety event payload bound to `safety_event:<id>:payload` (ADR 0006). */
    val encryptedPayload: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SafetyEventEntity) return false
        return id == other.id &&
            recordedAtEpochMs == other.recordedAtEpochMs &&
            encryptedPayload.contentEquals(other.encryptedPayload)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + recordedAtEpochMs.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        return result
    }
}
