package com.example.grounding.core.database

import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SafetyEventKind
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.SessionWithFeedback
import com.example.grounding.core.model.TriggerRelevance
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryExporterTest {
    @Test
    fun `formats sessions, feedback, and safety events as deterministic JSON`() {
        val json =
            HistoryExporter.toJson(
                exportedAtEpochMs = 1_700_000_500_000L,
                sessions =
                    listOf(
                        SessionWithFeedback(
                            session =
                                GroundingSessionRecord(
                                    id = "s-1",
                                    startedAtEpochMs = 1_700_000_000_000L,
                                    endedAtEpochMs = 1_700_000_060_000L,
                                    profile = GroundingProfile.QUICK,
                                    initiationSource = InitiationSource.APP,
                                    usedHapticsOnly = false,
                                    endReason = SessionEndReason.COMPLETED,
                                ),
                            feedback =
                                SessionFeedbackRecord(
                                    sessionId = "s-1",
                                    recordedAtEpochMs = 1_700_000_065_000L,
                                    outcome = SessionOutcome.MORE_CONNECTED,
                                    triggerRelevance = TriggerRelevance.UNKNOWN,
                                ),
                        ),
                    ),
                safetyEvents =
                    listOf(
                        SafetyEventRecord(
                            id = "e-1",
                            recordedAtEpochMs = 1_700_000_100_000L,
                            kind = SafetyEventKind.BLOCKED_INTERVENTION,
                            profile = GroundingProfile.STANDARD,
                            initiationSource = InitiationSource.APP,
                            reasonCode = "UNSAFE_ROUTE",
                        ),
                    ),
            )

        assertTrue(json.contains("\"schemaVersion\": 1"))
        assertTrue(json.contains("\"exportedAtEpochMs\": 1700000500000"))
        assertTrue(json.contains("\"profile\": \"QUICK\""))
        assertTrue(json.contains("\"outcome\": \"MORE_CONNECTED\""))
        assertTrue(json.contains("\"reasonCode\": \"UNSAFE_ROUTE\""))
    }
}
