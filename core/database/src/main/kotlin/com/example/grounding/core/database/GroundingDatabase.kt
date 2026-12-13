package com.example.grounding.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.grounding.core.database.dao.GroundingSessionDao
import com.example.grounding.core.database.dao.InterventionProfileDao
import com.example.grounding.core.database.dao.SafetyEventDao
import com.example.grounding.core.database.dao.SessionFeedbackDao
import com.example.grounding.core.database.entity.GroundingSessionEntity
import com.example.grounding.core.database.entity.InterventionProfileEntity
import com.example.grounding.core.database.entity.SafetyEventEntity
import com.example.grounding.core.database.entity.SessionFeedbackEntity

/**
 * Local encrypted history and profile configuration (architecture spec §14, ADR 0006).
 * Sensitive payloads are encrypted with Android Keystore-backed AES-256-GCM before storage.
 * Entities to add in later phases: TriggerCandidate, FeatureWindow, PersonalBaseline, ConsentRecord.
 */
@Database(
    entities = [
        GroundingSessionEntity::class,
        SessionFeedbackEntity::class,
        InterventionProfileEntity::class,
        SafetyEventEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class GroundingDatabase : RoomDatabase() {
    abstract fun groundingSessionDao(): GroundingSessionDao

    abstract fun sessionFeedbackDao(): SessionFeedbackDao

    abstract fun interventionProfileDao(): InterventionProfileDao

    abstract fun safetyEventDao(): SafetyEventDao
}
