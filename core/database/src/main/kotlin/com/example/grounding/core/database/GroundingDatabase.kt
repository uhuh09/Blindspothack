package com.example.grounding.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.grounding.core.database.dao.GroundingSessionDao
import com.example.grounding.core.database.entity.GroundingSessionEntity

/**
 * Local history (architecture spec §14). Entities to add as their phases land:
 * SessionFeedback, TriggerCandidate, FeatureWindow, PersonalBaseline,
 * InterventionProfile, ConsentRecord, SafetyEvent.
 *
 * Open decision: how sensitive records are encrypted (docs/roadmap.md). Do not store
 * feedback or monitoring data here until that is settled.
 */
@Database(
    entities = [GroundingSessionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class GroundingDatabase : RoomDatabase() {
    abstract fun groundingSessionDao(): GroundingSessionDao
}
