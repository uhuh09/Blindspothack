package com.example.grounding.engine.calibration

import com.example.grounding.engine.calibration.ReplayFilter.Decision
import com.example.grounding.engine.calibration.SyntheticChangeDetector.Companion.WINDOW_MS
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Random

/**
 * A fixed stress suite, separate from detector fixtures and the short demonstration.
 * Labels are for generating streams and evaluating results only. No training or parameter search.
 * Each run contributes 30 min after a 10 min warm-up. A late candidate never earns a hit.
 */
class ReplayEvaluationTest {
    private enum class Script(val target: Boolean = false) {
        ABRUPT(true),
        GRADUAL(true),
        WEAKER(true),
        LATE_RISE(true),
        BRIEF(true),
        SIGNAL_LOSS(true),
        CHANGE_AFTER_MOVEMENT(true),
        TYPICAL_USE,
        IDLE_DEVICE,
        READING_ON_STAND,
        ACTIVE_WALK,
        UNRELIABLE_WATCH,
        CHARGING,
        AFTER_EXERCISE,
        EARLY_PULSE_RISE,
        SPORADIC_CHANGES,
        MATCHED_LOOKALIKE,
    }

    private data class Trace(val windows: List<FeatureWindow>, val onset: Int, val duration: Int)

    private fun trace(
        script: Script,
        seed: Int,
    ): Trace {
        val rng = Random(20261213L + seed)

        fun between(
            a: Double,
            b: Double,
        ) = a + (b - a) * rng.nextDouble()

        // Matched trials share a profile, noise stream and onset. Each replay has a fresh baseline.
        val motion = between(0.24, 0.68)
        val use = between(6.0, 16.0)
        val pulse = between(57.0, 88.0)
        val onset = WARMUP + 10 + rng.nextInt(26)
        val duration = if (script == Script.BRIEF) 1 + seed % 3 else 6 + seed % 5
        val rise = between(12.0, 27.0)
        val mildRise = between(5.0, 16.0)
        val reducedMotion = between(0.045, 0.135)
        val longerUse = between(22.0, 29.0)
        val windows =
            List(WARMUP + SCORED) { i ->
                val index = i - onset
                val normal =
                    FeatureWindow(
                        (i + 1) * WINDOW_MS,
                        motion + between(-0.05, 0.05),
                        use + between(-2.5, 2.5),
                        pulse + between(-3.0, 3.0),
                        between(0.86, 1.0).toFloat(),
                        between(0.86, 1.0).toFloat(),
                        between(0.86, 1.0).toFloat(),
                    )
                val change =
                    normal.copy(
                        motionRms = between(0.01, 0.105),
                        screenActiveSeconds = between(25.5, 30.0),
                        wearableBpm = pulse + rise + between(-2.0, 2.0),
                    )
                val moving = normal.copy(motionRms = 1.66, wearableBpm = pulse + 27)
                when {
                    index in -5..-1 && script in listOf(Script.AFTER_EXERCISE, Script.CHANGE_AFTER_MOVEMENT) -> moving
                    index in -5..-1 && script == Script.EARLY_PULSE_RISE -> normal.copy(wearableBpm = pulse + 15)
                    index !in 0 until duration -> normal
                    else ->
                        when (script) {
                            Script.ABRUPT, Script.BRIEF, Script.CHANGE_AFTER_MOVEMENT,
                            Script.EARLY_PULSE_RISE, Script.MATCHED_LOOKALIKE,
                            -> change
                            Script.GRADUAL ->
                                if (index < 2) {
                                    normal.copy(
                                        motionRms = motion / 2,
                                        screenActiveSeconds = 20.0,
                                    )
                                } else {
                                    change
                                }
                            Script.WEAKER ->
                                change.copy(
                                    wearableBpm = pulse + mildRise,
                                    screenActiveSeconds = longerUse,
                                    motionRms = reducedMotion,
                                )
                            Script.LATE_RISE -> if (index < 2) change.copy(wearableBpm = pulse) else change
                            Script.SIGNAL_LOSS ->
                                if (index == 2) change.copy(wearableBpm = null, wearableQuality = 0f) else change
                            Script.TYPICAL_USE -> normal
                            Script.IDLE_DEVICE -> change.copy(screenActiveSeconds = 0.0)
                            Script.READING_ON_STAND -> change.copy(wearableBpm = normal.wearableBpm)
                            Script.ACTIVE_WALK -> moving
                            Script.UNRELIABLE_WATCH -> change.copy(wearableQuality = 0.35f)
                            Script.CHARGING -> change.copy(wearableBpm = null, wearableQuality = 0f)
                            Script.AFTER_EXERCISE -> change.copy(wearableBpm = pulse + 28 - index * 2)
                            Script.SPORADIC_CHANGES -> if (index % 4 == 3) normal else change
                        }
                }
            }
        return Trace(windows, onset, duration)
    }

    @Test
    fun matchedControlHasIdenticalMeasurements() {
        repeat(TRIALS) {
            assertEquals(trace(Script.ABRUPT, it), trace(Script.MATCHED_LOOKALIKE, it))
        }
    }

    @Test
    fun evaluateFixedScripts() {
        // Aggregate counts only. Never write time series or per-window feature values.
        println(
            "script,target,runs,minutes,raw,hits,falseOffers,withheld,skippedWindows,skippedEvents,cooldown,delaysSec",
        )
        for (script in Script.entries) {
            var raw = 0
            var falseOffers = 0
            var withheld = 0
            var skipped = 0
            var skippedEvents = 0
            var cooldown = 0
            val delays = mutableListOf<Long>()
            repeat(TRIALS) { seed ->
                val replay = ReplayFilter()
                val (windows, onset, duration) = trace(script, seed)
                val outcomes = windows.map(replay::accept)
                assertEquals(List(WARMUP) { Decision.LEARNING }, outcomes.take(WARMUP))
                val event = onset until onset + duration
                val missing = setOf(Decision.SKIPPED, Decision.LEARNING)
                if (script.target && event.any { outcomes[it] in missing }) skippedEvents++
                var hit = false
                for (i in WARMUP until outcomes.size) {
                    when (outcomes[i]) {
                        Decision.CANDIDATE -> {
                            raw++
                            if (script.target && i in event && !hit) {
                                hit = true
                                delays.add((i + 1 - onset) * WINDOW_MS / 1000)
                            } else {
                                falseOffers++
                            }
                        }
                        Decision.WITHHELD -> {
                            raw++
                            withheld++
                        }
                        Decision.LEARNING, Decision.SKIPPED -> skipped++
                        Decision.COOLDOWN -> cooldown++
                        Decision.OBSERVING -> Unit
                    }
                }
            }
            assertEquals(raw, delays.size + falseOffers + withheld)
            val timing =
                delays.groupingBy { it }.eachCount().toSortedMap().entries.joinToString(
                    "|",
                ) { "${it.key}x${it.value}" }
            val counts = "$script,${script.target},$TRIALS,${TRIALS * SCORED / 2},$raw,${delays.size},$falseOffers"
            println("$counts,$withheld,$skipped,$skippedEvents,$cooldown,$timing")
        }
    }

    private companion object {
        const val WARMUP = 20
        const val TRIALS = 24
        const val SCORED = 60
    }
}
