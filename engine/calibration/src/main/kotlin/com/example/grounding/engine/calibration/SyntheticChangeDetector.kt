package com.example.grounding.engine.calibration

import com.example.grounding.core.model.TriggerCandidate
import com.example.grounding.engine.calibration.DetectionResult.Reason
import com.example.grounding.engine.detection.AnomalyResult
import com.example.grounding.engine.detection.AnomalyScorer
import com.example.grounding.engine.detection.FeatureInput
import com.example.grounding.engine.detection.FeatureKind
import com.example.grounding.engine.detection.ScoringConfig
import kotlin.math.abs

/**
 * Offline debug replay only. Feed one synthetic stream serially, including its ordinary prefix.
 * The first [BASELINE_WINDOWS] consecutive usable, screen-active windows are observation only.
 * No separate fit call or labels. A missing family always breaks the run of evidence.
 *
 * Supply FeatureWindow(t, 0.5, 10.0, 70.0, 1f, 1f, 1f) for the prefix, advancing t by
 * [WINDOW_MS] for each window. Then feed new windows on the same clock. Four consecutive
 * FeatureWindow(t, 0.05, 29.0, 90.0, 1f, 1f, 1f) windows produce one silent candidate.
 * Call [reset] before a new independent replay.
 * A candidate only identifies a pattern in these derived values. Its cause is unknown.
 */
class SyntheticChangeDetector : BaselineEstimator {
    private val scorer = AnomalyScorer(ScoringConfig.ILLUSTRATIVE)
    private val history = ArrayDeque<Sample>()
    private var lastTimestampMs: Long? = null
    private var lastCandidateMs: Long? = null
    private var sustainedMs = 0L

    fun reset() {
        history.clear()
        lastTimestampMs = null
        lastCandidateMs = null
        sustainedMs = 0L
    }

    override fun baselineFor(feature: FeatureKind): FeatureBaseline? {
        if (history.size < BASELINE_WINDOWS) return null
        val values =
            when (feature) {
                FeatureKind.MOTION -> history.map { it.motion }
                FeatureKind.SCREEN -> history.map { it.screen }
                FeatureKind.WEARABLE -> history.map { it.wearable }
                FeatureKind.TRANSITIONS -> return null
            }
        val median = values.median()
        return FeatureBaseline(median, values.map { abs(it - median) }.median(), values.size)
    }

    /**
     * A gap or overlap discards that window and reanchors the cadence at its end. Older or
     * duplicate timestamps never move the clock backwards. All abstentions break evidence.
     */
    fun accept(window: FeatureWindow): DetectionResult {
        val now = window.timestampMs
        val previous = lastTimestampMs
        if (now < 0 || (previous != null && now <= previous)) return abstain(Reason.TIMING)
        lastTimestampMs = now
        // Subtract ordered nonnegative times. Adding durations to a timestamp can overflow.
        while (history.isNotEmpty() && now - history.first().timestampMs > MAX_AGE_MS) {
            history.removeFirst()
            // An expired reference must warm up again, without inheriting a partial prefix.
            if (history.size < BASELINE_WINDOWS) history.clear()
        }
        if (previous != null && now - previous != WINDOW_MS) return abstain(Reason.TIMING)

        val sample = window.validated() ?: return abstain(Reason.UNUSABLE_WINDOW)
        val last = lastCandidateMs
        // Timestamps mark ends. Require even the start of this window to be outside cooldown.
        if (last != null && now - last < COOLDOWN_MS + WINDOW_MS) return abstain(Reason.COOLDOWN)

        if (history.size < BASELINE_WINDOWS) {
            if (sample.screen == 0.0) return abstain(Reason.CALIBRATING)
            history.addLast(sample)
            return DetectionResult.Abstain(Reason.CALIBRATING)
        }

        // Score before updating. Neither a partial change nor an outlier trains the reference.
        val stillness = -change(FeatureKind.MOTION, sample.motion, MOTION_FLOOR)
        val screen = change(FeatureKind.SCREEN, sample.screen, SCREEN_FLOOR)
        val wearable = change(FeatureKind.WEARABLE, sample.wearable, WEARABLE_FLOOR)
        if (sample.screen > 0.0 &&
            abs(stillness) < MIN_CHANGE &&
            abs(screen) < MIN_CHANGE &&
            abs(wearable) < MIN_CHANGE
        ) {
            if (history.size == HISTORY_LIMIT) history.removeFirst()
            history.addLast(sample)
        }

        // All three directions must agree in the SAME window. High scores cannot compensate
        // for an idle display, ordinary movement or a wearable that did not independently rise.
        if (sample.motion > MAX_STILL_MOTION ||
            sample.screen < MIN_ACTIVE_SECONDS ||
            stillness < MIN_CHANGE ||
            screen < MIN_CHANGE ||
            wearable < MIN_CHANGE
        ) {
            return observe()
        }
        val inputs =
            listOf(
                FeatureInput(FeatureKind.MOTION, normalize(stillness), window.motionQuality),
                FeatureInput(FeatureKind.SCREEN, normalize(screen), window.screenQuality),
                FeatureInput(FeatureKind.WEARABLE, normalize(wearable), window.wearableQuality),
            )
        val score = scorer.score(inputs) as? AnomalyResult.Score ?: return abstain(Reason.UNUSABLE_WINDOW)
        if (score.value < MIN_SCORE) return observe()

        sustainedMs += WINDOW_MS
        if (sustainedMs < SUSTAINED_MS) return DetectionResult.Observing
        sustainedMs = 0L
        lastCandidateMs = now
        return DetectionResult.Candidate(
            TriggerCandidate(
                id = "synthetic-$now",
                createdAtMs = now,
                score = score.value,
                contributingFeatures = inputs.map { it.feature.name },
            ),
        )
    }

    private fun abstain(reason: Reason): DetectionResult {
        sustainedMs = 0L
        if (history.size < BASELINE_WINDOWS) history.clear()
        return DetectionResult.Abstain(reason)
    }

    private fun observe(): DetectionResult {
        sustainedMs = 0L
        return DetectionResult.Observing
    }

    private fun change(
        kind: FeatureKind,
        value: Double,
        floor: Double,
    ): Double {
        val base = checkNotNull(baselineFor(kind))
        return (value - base.median) / maxOf(floor, MAD_SCALE * base.medianAbsoluteDeviation)
    }

    private fun normalize(change: Double): Float = (change / FULL_CHANGE).coerceIn(0.0, 1.0).toFloat()

    private fun List<Double>.median(): Double {
        val ordered = sorted()
        return (ordered[(size - 1) / 2] + ordered[size / 2]) / 2.0
    }

    private data class Sample(
        val timestampMs: Long,
        val motion: Double,
        val screen: Double,
        val wearable: Double,
    )

    private fun FeatureWindow.validated(): Sample? {
        val motion = motionRms ?: return null
        val screen = screenActiveSeconds ?: return null
        val wearable = wearableBpm ?: return null
        if (motionQuality !in MIN_QUALITY..1f ||
            screenQuality !in MIN_QUALITY..1f ||
            wearableQuality !in MIN_QUALITY..1f ||
            motion !in 0.0..MAX_MOTION_RMS ||
            screen !in 0.0..WINDOW_SECONDS ||
            wearable !in 0.0..MAX_WEARABLE_BPM ||
            wearable == 0.0
        ) {
            return null
        }
        return Sample(timestampMs, motion, screen, wearable)
    }

    companion object {
        // Provisional replay constants only. Android architecture §§6.3–6.5 and safety rule 10.
        const val WINDOW_MS = 30_000L
        const val SUSTAINED_MS = 120_000L
        const val COOLDOWN_MS = 30L * 60_000L
        private const val WINDOW_SECONDS = WINDOW_MS / 1000.0
        private const val MIN_SCORE = 75f

        // Compress the week-long observation phase into one 10-minute synthetic context.
        // Keep at most six contexts (one hour of samples) and expire even sparse data after a week.
        const val BASELINE_WINDOWS = 20
        internal const val HISTORY_LIMIT = 6 * BASELINE_WINDOWS
        private const val MAX_AGE_MS = 7L * 24 * 60 * 60_000

        // Engineering choices for this one pattern, not validated cutoffs. Require reliable
        // inputs in every family and a nearly full active window with little absolute motion.
        private const val MIN_QUALITY = 0.8f
        private const val MIN_ACTIVE_SECONDS = 25.0
        private const val MAX_STILL_MOTION = 0.12

        // Synthetic input domain bounds also prevent overflow in median and deviation arithmetic.
        private const val MAX_MOTION_RMS = 100.0
        private const val MAX_WEARABLE_BPM = 300.0

        // Conventional MAD scaling. Unit-specific noise floors prevent flat simulated baselines
        // from turning rounding differences into evidence. Require two scales and cap at four.
        private const val MAD_SCALE = 1.4826
        private const val MOTION_FLOOR = 0.04
        private const val SCREEN_FLOOR = 2.0
        private const val WEARABLE_FLOOR = 4.0
        private const val MIN_CHANGE = 2.0
        private const val FULL_CHANGE = 4.0
    }
}
