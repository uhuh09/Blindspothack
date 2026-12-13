package com.example.grounding.engine.audio

import com.example.grounding.core.model.GroundingProfile

internal data class BundledAudioAsset(
    val rawResId: Int,
    /**
     * Must be true for pre-rendered binaural (`_binaural`) assets so OEM spatialization
     * is never enabled on top of them (ADR 0005, docs/conventions.md).
     */
    val isPrerenderedBinaural: Boolean,
    val loopDuringSession: Boolean = true,
)

/**
 * Maps grounding profiles to bundled raw audio assets (architecture spec §7, §8).
 * Narrated and pre-rendered binaural assets arrive after audio production and clinical review.
 */
internal object AudioAssetCatalog {
    fun assetFor(profile: GroundingProfile): BundledAudioAsset? =
        when (profile) {
            GroundingProfile.SILENT -> null
            GroundingProfile.GENTLE ->
                BundledAudioAsset(
                    rawResId = R.raw.gentle_ambient_bed_v1,
                    isPrerenderedBinaural = false,
                    loopDuringSession = true,
                )

            GroundingProfile.VOICE_FREE ->
                BundledAudioAsset(
                    rawResId = R.raw.voice_free_ambient_bed_v1,
                    isPrerenderedBinaural = false,
                    loopDuringSession = true,
                )

            GroundingProfile.AMBIENT ->
                BundledAudioAsset(
                    rawResId = R.raw.ambient_anchor_bed_v1,
                    isPrerenderedBinaural = false,
                    loopDuringSession = true,
                )

            GroundingProfile.STANDARD,
            GroundingProfile.QUICK,
            GroundingProfile.EXTERNAL_FOCUS,
            ->
                BundledAudioAsset(
                    rawResId = R.raw.standard_ambient_bed_v1,
                    isPrerenderedBinaural = false,
                    loopDuringSession = true,
                )
        }
}
