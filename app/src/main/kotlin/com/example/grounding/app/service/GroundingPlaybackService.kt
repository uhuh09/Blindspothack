package com.example.grounding.app.service

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Hosts authorized playback and its Media3 session (architecture spec §10).
 * Starts only on coordinator command; never auto-resumes an interrupted session.
 */
class GroundingPlaybackService : MediaSessionService() {
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = TODO("Roadmap phase 1")
}
