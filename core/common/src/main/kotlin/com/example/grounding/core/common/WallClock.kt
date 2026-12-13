package com.example.grounding.core.common

/**
 * Wall-clock time in epoch milliseconds. Use ONLY for user-facing history (`*EpochMs` fields)
 * and retention cutoffs (docs/architecture.md). Never use for timeouts, windows, or cooldowns;
 * use [MonotonicClock] for those.
 */
fun interface WallClock {
    fun nowEpochMs(): Long
}
