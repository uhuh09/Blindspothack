package com.example.grounding.core.model

/** How an active grounding session ended. */
enum class SessionEndReason {
    COMPLETED,
    USER_STOPPED,
    ROUTE_LOST,
    INTERRUPTED,
}

/** Local record of a completed or stopped grounding session (architecture spec §14). */
data class GroundingSessionRecord(
    val id: String,
    /** Wall-clock start timestamp, for user-facing history only. */
    val startedAtEpochMs: Long,
    /** Wall-clock end timestamp, or null if still active or not finalized. */
    val endedAtEpochMs: Long? = null,
    val profile: GroundingProfile,
    val initiationSource: InitiationSource,
    val usedHapticsOnly: Boolean,
    val endReason: SessionEndReason? = null,
)

/** Optional user-reported outcome and trigger relevance for a session (architecture spec §6.5, §14). */
data class SessionFeedbackRecord(
    val sessionId: String,
    val recordedAtEpochMs: Long,
    val outcome: SessionOutcome,
    val triggerRelevance: TriggerRelevance = TriggerRelevance.UNKNOWN,
)

/** Session paired with its optional feedback for display in Insights. */
data class SessionWithFeedback(
    val session: GroundingSessionRecord,
    val feedback: SessionFeedbackRecord? = null,
)

/** Category of local safety audit event (architecture spec §14). */
enum class SafetyEventKind {
    BLOCKED_INTERVENTION,
    ROUTE_LOST,
}

/** Local record of a blocked intervention or mid-session routing failure (architecture spec §14). */
data class SafetyEventRecord(
    val id: String,
    val recordedAtEpochMs: Long,
    val kind: SafetyEventKind,
    val profile: GroundingProfile,
    val initiationSource: InitiationSource,
    /** Stable enum name of the block or routing reason (e.g. "UNSAFE_ROUTE"). */
    val reasonCode: String,
)
