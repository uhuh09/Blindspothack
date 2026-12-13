package com.example.grounding.app

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.example.grounding.engine.audio.R as AudioR

/** Inspect the installed APK with the device's own decoders, without starting output. */
@RunWith(AndroidJUnit4::class)
class AcousticAssetsTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun allScoresAreStereoAndSeekable() {
        val tracks =
            mapOf(
                30 to
                    listOf(
                        AudioR.raw.cove_30_spatial_plain,
                        AudioR.raw.cove_30_spatial_guided,
                        AudioR.raw.cove_30_centered_plain,
                        AudioR.raw.cove_30_centered_guided,
                    ),
                90 to
                    listOf(
                        AudioR.raw.cove_90_spatial_plain,
                        AudioR.raw.cove_90_spatial_guided,
                        AudioR.raw.cove_90_centered_plain,
                        AudioR.raw.cove_90_centered_guided,
                    ),
                180 to
                    listOf(
                        AudioR.raw.cove_180_spatial_plain,
                        AudioR.raw.cove_180_spatial_guided,
                        AudioR.raw.cove_180_centered_plain,
                        AudioR.raw.cove_180_centered_guided,
                    ),
            )
        for ((seconds, resources) in tracks) {
            for (id in resources) {
                val reader = MediaExtractor()
                try {
                    app.resources.openRawResourceFd(id).use { reader.setDataSource(it) }
                    assertEquals(1, reader.trackCount)
                    val track = reader.getTrackFormat(0)
                    assertEquals(2, track.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                    assertEquals(24000, track.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                    reader.selectTrack(0)
                    val lengthUs = seconds * 1000000L
                    val stepUs = lengthUs / 3
                    // Seek forward, back to a previous section, then restart. Allow one AAC frame.
                    val frameUs = 1024 * 1e6 / 24000 + 1
                    for (targetUs in listOf(lengthUs / 2, 2 * stepUs, lengthUs - 2650000L, stepUs, 0L)) {
                        reader.seekTo(targetUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                        val landedUs = reader.sampleTime
                        assertTrue(landedUs >= 0)
                        assertEquals(targetUs.toDouble(), landedUs.toDouble(), frameUs)
                        assertTrue(reader.advance() && reader.sampleTime > landedUs)
                    }
                    assertEquals(seconds.toDouble(), track.getLong(MediaFormat.KEY_DURATION) / 1e6, 0.1)
                } finally {
                    reader.release()
                }
            }
        }
    }

    @Test
    fun eachGuideClipFitsBeforeTheNextEventEvenWhenLate() {
        val slots =
            mapOf(
                AudioR.raw.chime to 3000,
                AudioR.raw.color to 4500,
                AudioR.raw.hands to 4500,
                AudioR.raw.feet to 4500,
                AudioR.raw.room to 7350,
                AudioR.raw.finish to 2650,
            )
        for ((id, slot) in slots) {
            val player = requireNotNull(MediaPlayer.create(app, id))
            try {
                assertTrue(player.duration in 1000 until slot - 500)
            } finally {
                player.release()
            }
        }
    }
}
