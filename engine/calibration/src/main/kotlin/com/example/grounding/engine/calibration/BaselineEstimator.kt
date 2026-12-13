package com.example.grounding.engine.calibration

import com.example.grounding.engine.detection.FeatureKind

/**
 * Personal baseline from robust statistics (architecture spec §6.5): rolling median and
 * median absolute deviation per feature over ~7–14 days. Roadmap phase 3.
 */
interface BaselineEstimator {
    /** Null until enough observation data exists; callers must treat that as "no baseline", not zero. */
    fun baselineFor(feature: FeatureKind): FeatureBaseline?
}

data class FeatureBaseline(
    val median: Double,
    val medianAbsoluteDeviation: Double,
    val sampleCount: Int,
)
