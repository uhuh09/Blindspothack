package com.example.grounding.core.common

/**
 * Monotonic elapsed time in milliseconds. Use this for windows, timeouts and cooldowns.
 * Wall-clock time is only for user-facing history. The Android implementation uses
 * SystemClock.elapsedRealtime() and is provided in :app.
 */
fun interface MonotonicClock {
    fun nowMs(): Long
}
