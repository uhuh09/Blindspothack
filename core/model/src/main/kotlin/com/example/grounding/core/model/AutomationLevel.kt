package com.example.grounding.core.model

/**
 * How much the app may do on its own (architecture spec §11).
 * [MANUAL_ONLY] is the default and the only level enabled for the initial release.
 */
enum class AutomationLevel {
    MANUAL_ONLY,
    GENTLE_CHECK_IN,

    /** Experimental. Must stay unreachable from settings until validation (docs/roadmap.md). */
    AUTOMATIC_AMBIENT,
}
