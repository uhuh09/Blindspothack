package com.example.grounding.engine.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnomalyScorerTest {
    private val scorer = AnomalyScorer(ScoringConfig.ILLUSTRATIVE)

    @Test
    fun `full coverage produces weighted mean scaled to 100`() {
        val result =
            scorer.score(
                listOf(
                    FeatureInput(FeatureKind.MOTION, deviation = 1f, quality = 1f),
                    FeatureInput(FeatureKind.SCREEN, deviation = 0f, quality = 1f),
                    FeatureInput(FeatureKind.TRANSITIONS, deviation = 0f, quality = 1f),
                    FeatureInput(FeatureKind.WEARABLE, deviation = 0f, quality = 1f),
                ),
            )

        result as AnomalyResult.Score
        assertEquals(35f, result.value, 0.01f)
        assertEquals(1f, result.coverage, 0.001f)
    }

    @Test
    fun `missing features reduce coverage but add no evidence`() {
        val result =
            scorer.score(
                listOf(
                    FeatureInput(FeatureKind.MOTION, deviation = 0.5f, quality = 1f),
                    FeatureInput(FeatureKind.WEARABLE, deviation = 0.5f, quality = 1f),
                ),
            )

        result as AnomalyResult.Score
        assertEquals(50f, result.value, 0.01f)
        assertEquals(0.65f, result.coverage, 0.001f)
    }

    @Test
    fun `abstains when coverage is below minimum`() {
        val result = scorer.score(listOf(FeatureInput(FeatureKind.MOTION, deviation = 1f, quality = 1f)))

        assertTrue(result is AnomalyResult.Abstain)
    }

    @Test
    fun `abstains with no inputs`() {
        assertTrue(scorer.score(emptyList()) is AnomalyResult.Abstain)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects duplicate features`() {
        scorer.score(
            listOf(
                FeatureInput(FeatureKind.MOTION, deviation = 0f, quality = 1f),
                FeatureInput(FeatureKind.MOTION, deviation = 1f, quality = 1f),
            ),
        )
    }
}
