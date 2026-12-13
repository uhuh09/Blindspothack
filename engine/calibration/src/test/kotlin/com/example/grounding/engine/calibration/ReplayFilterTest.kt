package com.example.grounding.engine.calibration

import com.example.grounding.engine.calibration.ReplayFilter.Decision
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.WINDOW_MS
import org.junit.Assert.assertEquals
import org.junit.Test

class ReplayFilterTest {
    private val base = FeatureWindow(0, 0.38, 11.0, 76.0, 1f, 1f, 1f)
    private val shift = base.copy(motionRms = 0.06, screenActiveSeconds = 28.0, wearableBpm = 98.0)

    private fun run(context: List<FeatureWindow>): List<Decision> {
        val stream = List(20) { base } + context + List(6) { shift }
        val filter = ReplayFilter()
        return stream.mapIndexed { i, w -> filter.accept(w.copy(timestampMs = (i + 1) * WINDOW_MS)) }
    }

    @Test
    fun fourUsablePriorWindowsThenTwoMinutesOfChange() {
        val result = run(List(4) { base })
        assertEquals(List(20) { Decision.LEARNING }, result.take(20))
        assertEquals(List(7) { Decision.OBSERVING }, result.drop(20).take(7))
        assertEquals(Decision.CANDIDATE, result[27])
        assertEquals(listOf(Decision.COOLDOWN, Decision.COOLDOWN), result.takeLast(2))
    }

    @Test
    fun noOfferAfterRecentMovementEarlyRiseOrGap() {
        for (previous in listOf(
            base.copy(motionRms = 1.2),
            base.copy(wearableBpm = 95.0),
            base.copy(motionRms = null),
        )) {
            for (position in 0..3) {
                val result = run(List(4) { if (it == position) previous else base })
                assertEquals(Decision.WITHHELD, result[27])
                assertEquals(0, result.count { it == Decision.CANDIDATE })
            }
        }
    }

    @Test
    fun requireFullContextAndForgetOlderMotion() {
        assertEquals(Decision.WITHHELD, run(List(3) { base })[26])
        assertEquals(Decision.CANDIDATE, run(listOf(base.copy(motionRms = 1.6)) + List(4) { base })[28])
    }
}
