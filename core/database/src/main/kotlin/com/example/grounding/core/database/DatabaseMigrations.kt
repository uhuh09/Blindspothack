package com.example.grounding.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room migrations with exported schemas (`core/database/schemas/`).
 */
object DatabaseMigrations {
    /**
     * Migrates from v1 (scaffold-only unencrypted `grounding_session`, never wired in Phase 1)
     * to v2 with field-level AES-256-GCM encrypted payloads (ADR 0006, rule #22) and the Phase 2
     * feedback, profile configuration, and safety event tables.
     */
    val MIGRATION_1_2: Migration =
        object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // v1 was unwired scaffold-only; drop legacy plaintext table rather than carrying unencrypted data.
                db.execSQL("DROP TABLE IF EXISTS `grounding_session`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `grounding_session` (
                        `id` TEXT NOT NULL,
                        `startedAtEpochMs` INTEGER NOT NULL,
                        `encryptedPayload` BLOB NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_grounding_session_startedAtEpochMs` " +
                        "ON `grounding_session` (`startedAtEpochMs`)",
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `session_feedback` (
                        `sessionId` TEXT NOT NULL,
                        `recordedAtEpochMs` INTEGER NOT NULL,
                        `encryptedPayload` BLOB NOT NULL,
                        PRIMARY KEY(`sessionId`),
                        FOREIGN KEY(`sessionId`) REFERENCES `grounding_session`(`id`)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `intervention_profile` (
                        `profileName` TEXT NOT NULL,
                        `enabled` INTEGER NOT NULL,
                        `audioGain` REAL NOT NULL,
                        `preferHaptics` INTEGER NOT NULL,
                        PRIMARY KEY(`profileName`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `safety_event` (
                        `id` TEXT NOT NULL,
                        `recordedAtEpochMs` INTEGER NOT NULL,
                        `encryptedPayload` BLOB NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_safety_event_recordedAtEpochMs` " +
                        "ON `safety_event` (`recordedAtEpochMs`)",
                )
            }
        }
}
