package com.example.grounding.app.service

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.grounding.app.MainActivity
import com.example.grounding.engine.audio.Media3GroundingPlayer
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Hosts authorized playback and its Media3 session (architecture spec §10).
 * Starts only on coordinator command; never auto-resumes an interrupted session.
 */
@AndroidEntryPoint
class GroundingPlaybackService : MediaSessionService() {
    @Inject
    lateinit var coordinator: InterventionCoordinator

    @Inject
    lateinit var groundingPlayer: Media3GroundingPlayer

    private var mediaSession: MediaSession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val guardedPlayer =
            object : ForwardingPlayer(groundingPlayer.requireMainThreadPlayer()) {
                override fun play() {
                    // Never auto-resume or bypass SafetyGate from external media controls (rules #1, #13).
                    if (isAudioSessionAuthorized()) {
                        super.play()
                    }
                }

                override fun setPlayWhenReady(playWhenReady: Boolean) {
                    if (playWhenReady) {
                        if (isAudioSessionAuthorized()) {
                            super.setPlayWhenReady(true)
                        }
                    } else {
                        coordinator.dispatch(InterventionEvent.Stop)
                    }
                }

                override fun pause() {
                    coordinator.dispatch(InterventionEvent.Stop)
                }

                override fun stop() {
                    coordinator.dispatch(InterventionEvent.Stop)
                }
            }

        val sessionActivity =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        mediaSession =
            MediaSession.Builder(this, guardedPlayer)
                .setSessionActivity(sessionActivity)
                .build()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // Never keep an idle fake media session alive (architecture spec §10).
        if (!isAudioSessionAuthorized()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isAudioSessionAuthorized()) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    private fun isAudioSessionAuthorized(): Boolean =
        coordinator.state.value is InterventionState.Active &&
            coordinator.activeOutput.value == AllowedOutput.AUDIO
}
