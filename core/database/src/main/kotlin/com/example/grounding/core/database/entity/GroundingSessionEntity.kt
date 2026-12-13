package com.example.grounding.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "grounding_session")
data class GroundingSessionEntity(
    @PrimaryKey val id: String,
    /** Wall-clock time, for user-facing history only. */
    val startedAtEpochMs: Long,
    val endedAtEpochMs: Long?,
    /** [com.example.grounding.core.model.GroundingProfile] name. */
    val profile: String,
    /** [com.example.grounding.core.model.InitiationSource] name. */
    val initiationSource: String,
)
