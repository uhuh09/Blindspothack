package com.example.grounding.engine.detection

/**
 * Explainable weighted anomaly score (architecture spec §6.4):
 *
 *     S = Σ(w·q·f) / Σ(w·q)
 *
 * The result is an anomaly score on 0..100, not a probability of dissociation.
 * Missing features contribute no evidence. If the available evidence covers too little of
 * the configured weight, the scorer abstains instead of scoring on thin data.
 */
class AnomalyScorer(
    private val config: ScoringConfig,
) {
    fun score(inputs: List<FeatureInput>): AnomalyResult {
        require(inputs.map { it.feature }.toSet().size == inputs.size) {
            "Duplicate feature inputs: ${inputs.map { it.feature }}"
        }

        var weightedEvidence = 0.0
        var weightedQuality = 0.0
        for (input in inputs) {
            val weight =
                config.weights[input.feature]
                    ?: throw IllegalArgumentException("No weight configured for ${input.feature}")
            weightedEvidence += weight * input.quality * input.deviation
            weightedQuality += weight * input.quality
        }

        val coverage = weightedQuality / config.totalWeight
        if (weightedQuality <= 0.0 || coverage < config.minCoverage) {
            return AnomalyResult.Abstain(coverage.toFloat())
        }
        return AnomalyResult.Score(
            value = (weightedEvidence / weightedQuality * 100.0).toFloat(),
            coverage = coverage.toFloat(),
        )
    }
}

enum class FeatureKind {
    MOTION,
    SCREEN,
    TRANSITIONS,
    WEARABLE,
}

data class FeatureInput(
    val feature: FeatureKind,
    /** Normalized deviation from the personal baseline, 0..1. */
    val deviation: Float,
    /** Quality and freshness, 0..1. */
    val quality: Float,
) {
    init {
        require(deviation in 0f..1f) { "deviation out of range: $deviation" }
        require(quality in 0f..1f) { "quality out of range: $quality" }
    }
}

data class ScoringConfig(
    val weights: Map<FeatureKind, Float>,
    /** Minimum share of total configured weight (after quality) needed to score. */
    val minCoverage: Float,
) {
    val totalWeight: Double = weights.values.sumOf { it.toDouble() }

    init {
        require(weights.values.all { it > 0f }) { "Weights must be positive: $weights" }
        require(minCoverage in 0f..1f) { "minCoverage out of range: $minCoverage" }
    }

    companion object {
        /**
         * Illustrative weights from architecture spec §6.4. NOT validated.
         * minCoverage is a placeholder chosen for the scaffold; the spec gives no value.
         */
        val ILLUSTRATIVE =
            ScoringConfig(
                weights =
                    mapOf(
                        FeatureKind.MOTION to 0.35f,
                        FeatureKind.SCREEN to 0.20f,
                        FeatureKind.TRANSITIONS to 0.15f,
                        FeatureKind.WEARABLE to 0.30f,
                    ),
                minCoverage = 0.5f,
            )
    }
}

sealed interface AnomalyResult {
    data class Score(val value: Float, val coverage: Float) : AnomalyResult

    data class Abstain(val coverage: Float) : AnomalyResult
}
