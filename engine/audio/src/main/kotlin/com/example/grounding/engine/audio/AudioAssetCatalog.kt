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
 * Maps grounding profiles to bundled raw audio assets.
 * Phase 1 bundles one stereo ambient bed (`standard_ambient_bed_v1.ogg`); additional
 * profile-specific and narrated assets arrive after audio production and clinical review.
 */
internal object AudioAssetCatalog {
    fun assetFor(profile: GroundingProfile): BundledAudioAsset? =
        when (profile) {
            GroundingProfile.SILENT -> null
            GroundingProfile.STANDARD,
            GroundingProfile.QUICK,
            GroundingProfile.GENTLE,
            GroundingProfile.VOICE_FREE,
            GroundingProfile.EXTERNAL_FOCUS,
            GroundingProfile.AMBIENT,
            ->
                BundledAudioAsset(
                    rawResId = R.raw.standard_ambient_bed_v1,
                    isPrerenderedBinaural = false,
                    loopDuringSession = true,
                )
        }
}
