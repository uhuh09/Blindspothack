package com.example.grounding.core.model

/**
 * A proposed automatic intervention. The detector produces these; it never starts
 * playback itself. Every candidate goes through the safety gate (architecture spec §4).
 */
data class TriggerCandidate(
    val id: String,
    val createdAtMs: Long,
    /** Anomaly score on 0..100. Not a probability of dissociation. */
    val score: Float,
    val contributingFeatures: List<String>,
)
