package com.example.grounding.testing

import com.example.grounding.core.common.WallClock

class FakeWallClock(
    var currentEpochMs: Long = 1_700_000_000_000L,
) : WallClock {
    override fun nowEpochMs(): Long = currentEpochMs

    fun advanceBy(ms: Long) {
        currentEpochMs += ms
    }
}
