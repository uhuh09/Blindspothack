package com.example.grounding.engine.audio

import com.example.grounding.core.model.GroundingProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AudioAssetCatalogTest {
    @Test
    fun `silent profile has no audio asset`() {
        assertNull(AudioAssetCatalog.assetFor(GroundingProfile.SILENT))
    }

    @Test
    fun `all non-silent profiles resolve to non-binaural level 1 bundled assets`() {
        val nonSilent = GroundingProfile.entries.filter { it != GroundingProfile.SILENT }
        for (profile in nonSilent) {
            val asset = AudioAssetCatalog.assetFor(profile)
            assertNotNull("Expected asset for $profile", asset)
            assertFalse(asset!!.isPrerenderedBinaural)
        }
    }

    @Test
    fun `gentle, voice-free, ambient, and standard resolve to distinct bundled beds`() {
        val standard = AudioAssetCatalog.assetFor(GroundingProfile.STANDARD)!!
        val gentle = AudioAssetCatalog.assetFor(GroundingProfile.GENTLE)!!
        val voiceFree = AudioAssetCatalog.assetFor(GroundingProfile.VOICE_FREE)!!
        val ambient = AudioAssetCatalog.assetFor(GroundingProfile.AMBIENT)!!

        assertNotEquals(standard.rawResId, gentle.rawResId)
        assertNotEquals(standard.rawResId, voiceFree.rawResId)
        assertNotEquals(standard.rawResId, ambient.rawResId)
        assertNotEquals(gentle.rawResId, ambient.rawResId)
    }
}
