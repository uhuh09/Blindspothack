package com.example.grounding.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DatabaseMigrationSchemaTest {
    @Test
    fun `exported Room v1 and v2 schemas exist and v2 contains all Phase 2 tables`() {
        val schemaDir = File("schemas/com.example.grounding.core.database.GroundingDatabase")
        val v1 = File(schemaDir, "1.json")
        val v2 = File(schemaDir, "2.json")

        assertTrue("Expected exported v1 schema at ${v1.path}", v1.exists())
        assertTrue("Expected exported v2 schema at ${v2.path}", v2.exists())

        val v2Content = v2.readText()
        assertTrue(v2Content.contains("\"tableName\": \"grounding_session\""))
        assertTrue(v2Content.contains("\"columnName\": \"encryptedPayload\""))
        assertTrue(v2Content.contains("\"tableName\": \"session_feedback\""))
        assertTrue(v2Content.contains("\"tableName\": \"intervention_profile\""))
        assertTrue(v2Content.contains("\"tableName\": \"safety_event\""))
        assertTrue(v2Content.contains("index_grounding_session_startedAtEpochMs"))
        assertTrue(v2Content.contains("index_safety_event_recordedAtEpochMs"))
        assertEquals(1, DatabaseMigrations.MIGRATION_1_2.startVersion)
        assertEquals(2, DatabaseMigrations.MIGRATION_1_2.endVersion)
    }
}
