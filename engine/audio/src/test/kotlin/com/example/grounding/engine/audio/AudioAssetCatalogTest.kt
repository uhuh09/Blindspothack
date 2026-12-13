package com.example.grounding.engine.audio

import com.example.grounding.core.model.GroundingProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AudioAssetCatalogTest {
    @Test
    fun `silent profile has no audio asset`() {
        assertNull(AudioAssetCatalog.assetFor(GroundingProfile.SILENT))
    }

    @Test
    fun `standard profile resolves to bundled stereo asset`() {
        val asset = AudioAssetCatalog.assetFor(GroundingProfile.STANDARD)
        assertNotNull(asset)
        assertFalse(asset!!.isPrerenderedBinaural)
    }
}
