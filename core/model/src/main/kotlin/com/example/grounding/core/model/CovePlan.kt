package com.example.grounding.core.model

enum class SoundMode { SPATIAL, CENTERED, TAPS, SILENT }

enum class Anchor { HANDS, FEET, COLOR }

/** Durations and cue times match ios/Shared/CuePlan.swift. Never persist voice consent. */
data class CovePlan(
    val duration: Int = 90,
    val mode: SoundMode = SoundMode.SPATIAL,
    val anchor: Anchor = Anchor.HANDS,
    /** In-memory revision of the headphones the user confirmed, never a device identifier. */
    val voiceConnection: Long? = null,
    val taps: Boolean = false,
    val gain: Float = 0.38f,
) {
    init {
        require(duration in supportedDurations)
        require(gain in gainRange)
    }

    val voice get() = voiceConnection != null
    val audible get() = mode == SoundMode.SPATIAL || mode == SoundMode.CENTERED
    val vibrates get() = mode == SoundMode.TAPS || (audible && taps)
    val length get() = duration * 1000L
    val third get() = length / 3

    fun cues(): List<Long> =
        buildList {
            for (section in 0..1) {
                var time =
                    if (!voice) {
                        180L
                    } else if (section == 0) {
                        3000L
                    } else {
                        4500L
                    }
                val cutoff = third - if (section == 0) 850L else 2000L
                while (time < cutoff) {
                    add(section * third + time)
                    time += if (section == 0) 2760L else 4600L
                }
            }
            add(2 * third) // Optional tap only. The recording leaves room to hear the surroundings.
            if (!voice) add(length - 2650)
        }

    companion object {
        val supportedDurations = listOf(30, 90, 180)
        val gainRange = 0.01f..1f
    }
}
