package com.example.grounding.core.model

/**
 * Detection relevance and intervention outcome are recorded separately (architecture spec §6.5, §13).
 * A missing answer is always [UNKNOWN] / null, never inferred as recovery or emergency.
 */
enum class TriggerRelevance {
    NEEDED,
    NOT_NEEDED,
    NOT_NOW,
    UNKNOWN,
}

enum class SessionOutcome {
    MORE_CONNECTED,
    ABOUT_THE_SAME,
    LESS_COMFORTABLE,
    NOT_SURE,
    SKIPPED,
}
