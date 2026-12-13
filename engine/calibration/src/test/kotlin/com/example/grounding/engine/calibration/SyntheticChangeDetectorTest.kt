package com.example.grounding.engine.calibration

import com.example.grounding.engine.calibration.DetectionResult.Abstain
import com.example.grounding.engine.calibration.DetectionResult.Candidate
import com.example.grounding.engine.calibration.DetectionResult.Observing
import com.example.grounding.engine.calibration.DetectionResult.Reason
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.BASELINE_WINDOWS
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.COOLDOWN_MS
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.HISTORY_LIMIT
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.WINDOW_MS
import com.example.grounding.engine.detection.FeatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntheticChangeDetectorTest {
    private val ordinary = FeatureWindow(0L, 0.5, 10.0, 70.0, 1f, 1f, 1f)
    private val changed = FeatureWindow(0L, 0.05, 29.0, 90.0, 1f, 1f, 1f)
    private val detector = SyntheticChangeDetector()
    private var now = 0L

    private fun feed(window: FeatureWindow): DetectionResult {
        now += WINDOW_MS
        return detector.accept(window.copy(timestampMs = now))
    }

    private fun calibrate(window: FeatureWindow = ordinary) {
        repeat(BASELINE_WINDOWS) { assertEquals(Abstain(Reason.CALIBRATING), feed(window)) }
    }

    private fun sustained(window: FeatureWindow = changed): Candidate {
        repeat(3) { assertEquals(Observing, feed(window)) }
        return feed(window) as Candidate
    }

    @Test
    fun observationRequiresConsecutiveUsableWindows() {
        repeat(BASELINE_WINDOWS - 1) { feed(ordinary) }
        assertNull(detector.baselineFor(FeatureKind.MOTION))
        assertEquals(Abstain(Reason.UNUSABLE_WINDOW), feed(ordinary.copy(wearableQuality = 0f)))
        repeat(BASELINE_WINDOWS - 1) { feed(ordinary) }
        assertNull(detector.baselineFor(FeatureKind.WEARABLE))
        assertEquals(Abstain(Reason.CALIBRATING), feed(ordinary))
        assertEquals(FeatureBaseline(70.0, 0.0, 20), detector.baselineFor(FeatureKind.WEARABLE))
        assertNull(detector.baselineFor(FeatureKind.TRANSITIONS))
    }

    @Test
    fun idleDisplayAndSkippedWindowsCannotCompleteCalibration() {
        repeat(BASELINE_WINDOWS - 1) { feed(ordinary) }
        feed(ordinary.copy(screenActiveSeconds = 0.0))
        repeat(BASELINE_WINDOWS - 1) { feed(ordinary) }
        assertNull(detector.baselineFor(FeatureKind.SCREEN))
        now += WINDOW_MS
        assertEquals(Abstain(Reason.TIMING), feed(ordinary))
        calibrate()
        assertEquals(BASELINE_WINDOWS, detector.baselineFor(FeatureKind.SCREEN)?.sampleCount)
    }

    @Test
    fun mediansAndAbsoluteDeviationsResistOutliersPerFamily() {
        repeat(9) { feed(ordinary.copy(motionRms = 0.25, screenActiveSeconds = 8.0, wearableBpm = 68.0)) }
        repeat(9) { feed(ordinary.copy(motionRms = 0.75, screenActiveSeconds = 12.0, wearableBpm = 72.0)) }
        feed(ordinary.copy(motionRms = 0.01, screenActiveSeconds = 1.0, wearableBpm = 20.0))
        feed(ordinary.copy(motionRms = 50.0, screenActiveSeconds = 30.0, wearableBpm = 200.0))
        assertEquals(FeatureBaseline(0.5, 0.25, 20), detector.baselineFor(FeatureKind.MOTION))
        assertEquals(FeatureBaseline(10.0, 2.0, 20), detector.baselineFor(FeatureKind.SCREEN))
        assertEquals(FeatureBaseline(70.0, 2.0, 20), detector.baselineFor(FeatureKind.WEARABLE))
        // Here even 0.05 is within two robust scales of ordinary motion.
        repeat(10) { assertEquals(Observing, feed(changed)) }
    }

    @Test
    fun historyRollsAndDoesNotLearnPartialOrSustainedChanges() {
        calibrate()
        repeat(HISTORY_LIMIT + 1) { feed(ordinary.copy(wearableBpm = 72.0)) }
        val expected = FeatureBaseline(72.0, 0.0, HISTORY_LIMIT)
        assertEquals(expected, detector.baselineFor(FeatureKind.WEARABLE))
        repeat(HISTORY_LIMIT) { feed(ordinary.copy(wearableBpm = 120.0)) }
        sustained()
        assertEquals(expected, detector.baselineFor(FeatureKind.WEARABLE))
    }

    @Test
    fun staleHistoryCannotAuthorizeAnotherReplay() {
        calibrate()
        now += 8L * 24 * 60 * 60_000
        assertEquals(Abstain(Reason.TIMING), feed(changed))
        assertNull(detector.baselineFor(FeatureKind.MOTION))
        repeat(4) { assertEquals(Abstain(Reason.CALIBRATING), feed(changed)) }
    }

    @Test
    fun noCandidateForOrdinaryActivityIdleStillnessOrPartialChanges() {
        calibrate()
        val controls =
            listOf(
                ordinary,
                ordinary.copy(motionRms = 0.01),
                ordinary.copy(screenActiveSeconds = 30.0),
                ordinary.copy(wearableBpm = 115.0),
                changed.copy(screenActiveSeconds = 0.0),
                changed.copy(screenActiveSeconds = 24.0),
                changed.copy(motionRms = 0.25),
                changed.copy(motionRms = 1.2),
                changed.copy(wearableBpm = 70.0),
                changed.copy(wearableBpm = 49.0),
            )
        for (control in controls) repeat(12) { assertEquals(Observing, feed(control)) }
        repeat(15) {
            assertEquals(Observing, feed(changed.copy(wearableBpm = 70.0)))
            assertEquals(Observing, feed(changed.copy(motionRms = 0.5)))
        }
    }

    @Test
    fun sameStreamDoesNotTriggerWhenItMatchesTheIndividualBaseline() {
        calibrate(changed)
        repeat(20) { assertEquals(Observing, feed(changed)) }
        detector.reset()
        calibrate()
        val candidate = sustained().candidate
        assertEquals(now, candidate.createdAtMs)
        assertEquals(listOf("MOTION", "SCREEN", "WEARABLE"), candidate.contributingFeatures)
        assertEquals(100f, candidate.score, 0.001f)
    }

    @Test
    fun flatBaselineDoesNotMagnifyTinyDifferences() {
        calibrate(ordinary.copy(motionRms = 0.06, screenActiveSeconds = 28.9, wearableBpm = 89.99))
        repeat(20) { assertEquals(Observing, feed(changed)) }
    }

    @Test
    fun allFamiliesMustAlsoPassTheWeightedThreshold() {
        calibrate(ordinary.copy(motionRms = 0.2, screenActiveSeconds = 20.0))
        // All three changes clear two scales but average only 62.5 on the internal scale.
        val moderate = FeatureWindow(0L, 0.10, 25.0, 80.0, 1f, 1f, 1f)
        repeat(5) { assertEquals(Observing, feed(moderate)) }
        val stronger = changed.copy(motionRms = 0.04, wearableBpm = 78.0, wearableQuality = 0.8f)
        val expected = 100f * (0.35f + 0.20f + 0.30f * 0.8f * 0.5f) / (0.35f + 0.20f + 0.30f * 0.8f)
        assertEquals(expected, sustained(stronger).candidate.score, 0.001f)
    }

    @Test
    fun noisySyntheticPrefixAndVaryingInputsRequireTwoWholeMinutes() {
        now = 1_234L
        repeat(BASELINE_WINDOWS) {
            val delta = (it % 5) - 2
            feed(
                ordinary.copy(
                    motionRms = 0.42 + delta * 0.02,
                    screenActiveSeconds = 13.0 + delta,
                    wearableBpm = 77.0 - delta,
                ),
            )
        }
        val start = now
        repeat(4) {
            val window = FeatureWindow(0L, 0.02 + it * 0.02, 26.0 + it, 94.0 + it, 0.94f, 0.89f, 0.93f)
            val result = feed(window)
            if (it < 3) {
                assertEquals(Observing, result)
            } else {
                assertEquals(start + 120_000L, (result as Candidate).candidate.createdAtMs)
            }
        }
    }

    @Test
    fun shortRunsDoNotAccumulateAcrossOrdinaryWindows() {
        calibrate()
        repeat(5) {
            repeat(3) { assertEquals(Observing, feed(changed)) }
            assertEquals(Observing, feed(ordinary))
        }
        sustained()
    }

    @Test
    fun missingBadOrStaleDataBreaksEvidenceWithoutTraining() {
        val unusable =
            listOf(
                changed.copy(motionRms = null),
                changed.copy(screenActiveSeconds = null),
                changed.copy(wearableBpm = null),
                changed.copy(motionRms = Double.NaN),
                changed.copy(motionRms = -0.01),
                changed.copy(motionRms = Double.MAX_VALUE),
                changed.copy(screenActiveSeconds = Double.NaN),
                changed.copy(screenActiveSeconds = 30.01),
                changed.copy(screenActiveSeconds = -1.0),
                changed.copy(wearableBpm = Double.POSITIVE_INFINITY),
                changed.copy(wearableBpm = 0.0),
                changed.copy(wearableBpm = -1.0),
                changed.copy(motionQuality = 0.79f),
                changed.copy(screenQuality = Float.NaN),
                changed.copy(wearableQuality = Float.NEGATIVE_INFINITY),
                changed.copy(motionQuality = 1.1f),
                changed.copy(screenQuality = 0.7f),
                changed.copy(wearableQuality = 0f),
            )
        calibrate()
        for (bad in unusable) {
            repeat(3) { assertEquals(Observing, feed(changed)) }
            assertEquals(Abstain(Reason.UNUSABLE_WINDOW), feed(bad))
        }
        assertEquals(BASELINE_WINDOWS, detector.baselineFor(FeatureKind.MOTION)?.sampleCount)
        sustained()
    }

    @Test
    fun gapsOverlapsDuplicatesAndBackwardTimesBreakEvidence() {
        assertEquals(Abstain(Reason.TIMING), detector.accept(ordinary.copy(timestampMs = -1L)))
        calibrate()
        for (delta in listOf(0L, -WINDOW_MS, WINDOW_MS - 1L, WINDOW_MS + 1L, WINDOW_MS * 2)) {
            repeat(3) { assertEquals(Observing, feed(changed)) }
            val timestamp = now + delta
            assertEquals(Abstain(Reason.TIMING), detector.accept(changed.copy(timestampMs = timestamp)))
            now = maxOf(timestamp, now)
        }
        sustained()
    }

    @Test
    fun onlyFullWindowsAfterCooldownCountTowardsAnotherCandidate() {
        calibrate()
        val first = sustained().candidate
        repeat((COOLDOWN_MS / WINDOW_MS).toInt()) {
            assertEquals(Abstain(Reason.COOLDOWN), feed(changed))
        }
        val second = sustained().candidate
        assertEquals(first.createdAtMs + COOLDOWN_MS + 120_000L, second.createdAtMs)
        assertTrue(first.id != second.id)
    }

    @Test
    fun cooldownCannotOverflowWhenTimestampsApproachLongLimit() {
        now = Long.MAX_VALUE - (BASELINE_WINDOWS + 5) * WINDOW_MS
        calibrate()
        sustained()
        assertEquals(Abstain(Reason.COOLDOWN), feed(changed))
        assertEquals(Long.MAX_VALUE, now)
        assertEquals(Abstain(Reason.TIMING), detector.accept(changed.copy(timestampMs = Long.MIN_VALUE)))
    }

    @Test
    fun resetErasesCooldownEvidenceHistoryAndClock() {
        calibrate()
        val first = sustained()
        detector.reset()
        now = 0L
        assertNull(detector.baselineFor(FeatureKind.MOTION))
        calibrate()
        repeat(3) { feed(changed) }
        detector.reset()
        now = 0L
        calibrate()
        assertEquals(first, sustained())
    }
}
