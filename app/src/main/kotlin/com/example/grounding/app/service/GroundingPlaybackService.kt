package com.example.grounding.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommands
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.engine.audio.Media3GroundingPlayer
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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

    @Inject
    lateinit var preferencesCache: PreferencesRuntimeCache

    private var mediaSession: MediaSession? = null
    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val guardedPlayer =
            object : ForwardingPlayer(groundingPlayer.requireMainThreadPlayer()) {
                override fun play() {
                    // Never auto-resume or bypass SafetyGate from external media controls (rules #1, #13).
                    if (isAudioSessionAuthorized() && groundingPlayer.isPlaying) {
                        super.play()
                    }
                }

                override fun setPlayWhenReady(playWhenReady: Boolean) {
                    if (playWhenReady) {
                        if (isAudioSessionAuthorized() && groundingPlayer.isPlaying) {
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
                // Only the route-verified player may change gain, content, or audio attributes.
                .setCallback(
                    object : MediaSession.Callback {
                        override fun onConnect(
                            session: MediaSession,
                            controller: MediaSession.ControllerInfo,
                        ): MediaSession.ConnectionResult {
                            if (controller.uid != Process.myUid() && !controller.isTrusted) {
                                return MediaSession.ConnectionResult.reject()
                            }
                            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                                .setAvailableSessionCommands(SessionCommands.EMPTY)
                                .setAvailablePlayerCommands(
                                    Player.Commands.Builder().addAll(
                                        Player.COMMAND_PLAY_PAUSE,
                                        Player.COMMAND_STOP,
                                        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                                        Player.COMMAND_GET_TIMELINE,
                                        Player.COMMAND_GET_METADATA,
                                        Player.COMMAND_GET_AUDIO_ATTRIBUTES,
                                        Player.COMMAND_GET_VOLUME,
                                        Player.COMMAND_GET_DEVICE_VOLUME,
                                    ).build(),
                                )
                                .build()
                        }
                    },
                )
                .setSessionActivity(sessionActivity)
                .build().also { addSession(it) }
    }

    @OptIn(UnstableApi::class)
    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        if (intent?.action == ACTION_START) {
            try {
                promoteForPlayback()
            } catch (_: IllegalStateException) {
                interruptFailedStart(startId)
                return START_NOT_STICKY
            } catch (_: SecurityException) {
                interruptFailedStart(startId)
                return START_NOT_STICKY
            }
            val active = coordinator.state.value as? InterventionState.Active
            if (active != null && coordinator.activeOutput.value == AllowedOutput.AUDIO) {
                if (intent.getStringExtra(EXTRA_SESSION_ID) == active.sessionId) {
                    playbackScope.launch {
                        val gain =
                            active.previewGain ?: withTimeoutOrNull(PREFERENCES_TIMEOUT_MS) {
                                preferencesCache.awaitInitialAudioGain()
                            }
                        val current = coordinator.state.value as? InterventionState.Active
                        if (current?.sessionId != active.sessionId || !isAudioSessionAuthorized()) return@launch
                        if (gain == null) {
                            coordinator.dispatch(InterventionEvent.Interrupted)
                        } else {
                            groundingPlayer.beginForegroundPlayback(
                                sessionId = active.sessionId,
                                profile = active.profile,
                                gain = gain,
                                preview = active.previewGain != null,
                            )
                        }
                    }
                }
            } else {
                stopSelfResult(startId)
            }
            return START_NOT_STICKY
        }
        // Never keep an idle fake media session alive (architecture spec §10).
        if (!isAudioSessionAuthorized()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun interruptFailedStart(startId: Int) {
        if (isAudioSessionAuthorized()) coordinator.dispatch(InterventionEvent.Interrupted)
        stopSelfResult(startId)
    }

    @OptIn(UnstableApi::class)
    private fun promoteForPlayback() {
        val channelId = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channelId, getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW),
        )
        val notification =
            Notification.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_launcher_placeholder)
                .setContentTitle(getString(R.string.app_name))
                .setContentIntent(mediaSession?.sessionActivity)
                .build()
        startForeground(
            DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!isAudioSessionAuthorized()) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        playbackScope.cancel()
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        private const val PREFERENCES_TIMEOUT_MS = 2_500L
        internal const val ACTION_START = "com.example.grounding.START_PLAYBACK"
        internal const val EXTRA_SESSION_ID = "session_id"
    }

    private fun isAudioSessionAuthorized(): Boolean =
        coordinator.state.value is InterventionState.Active &&
            coordinator.activeOutput.value == AllowedOutput.AUDIO
}
