package com.example.grounding.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** Per-profile audio and haptic configuration (architecture spec §14). */
@Entity(tableName = "intervention_profile")
data class InterventionProfileEntity(
    @PrimaryKey val profileName: String,
    val enabled: Boolean,
    val audioGain: Float,
    val preferHaptics: Boolean,
)
