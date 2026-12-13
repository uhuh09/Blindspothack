package com.example.grounding.testing

import com.example.grounding.core.common.MonotonicClock

class FakeMonotonicClock(
    var currentMs: Long = 0L,
) : MonotonicClock {
    override fun nowMs(): Long = currentMs

    fun advanceBy(ms: Long) {
        require(ms >= 0) { "Monotonic time cannot go backwards" }
        currentMs += ms
    }
}
