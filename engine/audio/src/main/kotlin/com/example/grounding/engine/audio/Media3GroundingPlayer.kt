package com.example.grounding.engine.audio

import android.content.Context
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.engine.intervention.GroundingPlayer

/**
 * Level 1 (stereo) and pre-rendered level 2 (binaural) playback of bundled assets
 * (architecture spec §7). Never raises system volume; starts at the user-previewed gain.
 */
class Media3GroundingPlayer(
    private val context: Context,
) : GroundingPlayer {
    override fun start(
        sessionId: String,
        profile: GroundingProfile,
    ): Unit = TODO("Roadmap phase 1")

    override fun stop(): Unit = TODO("Roadmap phase 1")
}
