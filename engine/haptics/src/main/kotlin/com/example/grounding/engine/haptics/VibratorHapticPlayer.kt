package com.example.grounding.engine.haptics

import android.content.Context
import com.example.grounding.engine.intervention.HapticPattern
import com.example.grounding.engine.intervention.HapticPlayer

/** Predictable, low-amplitude patterns via VibratorManager (architecture spec §2, §11). */
class VibratorHapticPlayer(
    private val context: Context,
) : HapticPlayer {
    override fun start(pattern: HapticPattern): Unit = TODO("Roadmap phase 1")

    override fun stop(): Unit = TODO("Roadmap phase 1")
}
