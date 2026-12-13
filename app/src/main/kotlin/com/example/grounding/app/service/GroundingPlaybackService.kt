package com.example.grounding.app.service

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.UserManager
import android.widget.Toast
import com.example.grounding.app.MainActivity
import com.example.grounding.app.R
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.feature.home.savedCovePlan
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

/** Private service. The system controls the coordinator, never the underlying audio player. */
@AndroidEntryPoint
class GroundingPlaybackService : Service() {
    @Inject lateinit var coordinator: InterventionCoordinator

    @Inject lateinit var routes: AudioRouteSource

    @Inject internal lateinit var lockedStart: LockedStart
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val controls by lazy { PlaybackControls(coordinator, routes) }
    private val instance = UUID.randomUUID()
    private var mediaSession: MediaSession? = null
    private var mediaRevision = 0L
    private var observer: Job? = null
    private val open by lazy {
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.playback_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    // A rapid Stop then Start can skip the idle emission. Old controllers must lose their token.
    private fun currentMedia(): MediaSession {
        val revision = coordinator.playbackRevision
        val existing = mediaSession
        if (existing != null && mediaRevision == revision) return existing
        releaseMedia()
        mediaRevision = revision
        return MediaSession(this, "Cove").also {
            it.setSessionActivity(open)
            mediaSession = it
        }
    }

    private fun releaseMedia() {
        mediaSession?.setCallback(null)
        mediaSession?.release()
        mediaSession = null
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val active = coordinator.state.value as? Active
        if (intent?.action == LOCKED_TILE) {
            val locked =
                getSystemService(KeyguardManager::class.java).isKeyguardLocked &&
                    getSystemService(UserManager::class.java).isUserUnlocked
            val requestedId = intent.identifier
            if (requestedId == null) {
                // Android 10–14 can acquire focus directly in the tile's playback service.
                if (active == null && !promote(notification().build())) return START_NOT_STICKY
                lockedStart.consume(intent.getStringExtra(TAP), locked) { savedCovePlan(this) }
            } else if (locked) {
                controls.tile(requestedId) { savedCovePlan(this) }
            }
            if ((coordinator.state.value as? Active)?.paused != false) {
                Toast.makeText(this, R.string.playback_open, Toast.LENGTH_SHORT).show()
            }
        } else if (active != null && intent?.identifier == "$instance/${active.sessionId}") {
            when (intent.action) {
                PLAY -> controls.command(active.sessionId, InterventionEvent.Resume)
                PAUSE -> controls.command(active.sessionId, InterventionEvent.Pause)
                STOP -> controls.command(active.sessionId, InterventionEvent.Stop)
            }
        }
        if (observer == null) observePlayback()
        return START_NOT_STICKY
    }

    private fun observePlayback() {
        observer =
            scope.launch {
                coordinator.state
                    .map { state ->
                        // Keep Stop for an interrupted session without handing Play to a new service.
                        (state as? Active)?.takeIf { controls.attach(it) || (it.paused && controls.owns(it)) }
                    }
                    // Android advances the displayed position. Don't rebuild controls on every 45 ms tick.
                    .distinctUntilChangedBy { Triple(it?.sessionId, it?.paused, it?.message != null) }
                    .collectLatest { active ->
                        if (active == null) {
                            stopSelf()
                            return@collectLatest
                        }
                        showControls(active)
                        if (active.paused) {
                            // A short pause keeps Play available. Never hold an idle service indefinitely.
                            delay(PAUSE_WINDOW_MS)
                            if (coordinator.state.value === active) stopSelf()
                        }
                    }
            }
    }

    private fun notification() =
        Notification
            .Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_cove_sun)
            .setContentTitle(getString(R.string.app_name))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)

    private fun showControls(active: Active) {
        val id = active.sessionId
        val paused = active.paused
        val media = currentMedia()
        media.setCallback(
            object : MediaSession.Callback() {
                override fun onPlay() = controls.command(id, InterventionEvent.Resume)

                override fun onPause() = controls.command(id, InterventionEvent.Pause)

                override fun onStop() = controls.command(id, InterventionEvent.Stop)

                override fun onCustomAction(
                    action: String,
                    extras: Bundle?,
                ) {
                    if (action == STOP) onStop()
                }
            },
        )
        media.setMetadata(
            MediaMetadata
                .Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, getString(R.string.app_name))
                .putLong(MediaMetadata.METADATA_KEY_DURATION, active.plan.length)
                .build(),
        )
        val stopOnly = active.message != null
        val toggle = if (paused) PlaybackState.ACTION_PLAY else PlaybackState.ACTION_PAUSE
        val actions = if (stopOnly) 0L else toggle or PlaybackState.ACTION_PLAY_PAUSE
        val state = if (paused) PlaybackState.STATE_PAUSED else PlaybackState.STATE_PLAYING
        media.setPlaybackState(
            PlaybackState
                .Builder()
                .setActions(actions or PlaybackState.ACTION_STOP)
                .addCustomAction(STOP, getString(R.string.playback_stop), R.drawable.ic_stop)
                .setState(state, active.positionMs, if (paused) 0f else 1f)
                .build(),
        )
        media.isActive = true
        // Older versions of System UI read notification actions instead of PlaybackState.
        val card = notification().setOngoing(!paused)
        val style = Notification.MediaStyle().setMediaSession(media.sessionToken)
        if (stopOnly) {
            style.setShowActionsInCompactView(0)
        } else {
            val toggleAction =
                if (paused) {
                    action(id, PLAY, android.R.drawable.ic_media_play, R.string.playback_play)
                } else {
                    action(id, PAUSE, android.R.drawable.ic_media_pause, R.string.playback_pause)
                }
            card.addAction(toggleAction)
            style.setShowActionsInCompactView(0, 1)
        }
        card.addAction(action(id, STOP, R.drawable.ic_stop, R.string.playback_stop))
        promote(card.setStyle(style).build())
    }

    private fun action(
        id: String,
        name: String,
        icon: Int,
        label: Int,
    ): Notification.Action {
        val intent = Intent(this, javaClass).setAction(name).setIdentifier("$instance/$id")
        val pending = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), pending).build()
    }

    private fun promote(notification: Notification): Boolean {
        try {
            startForeground(341, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            return true
        } catch (_: IllegalStateException) {
            // Foreground playback may be restricted while the device is locked.
        } catch (_: SecurityException) {
            // Fail closed if the device denies foreground playback.
        }
        coordinator.dispatch(InterventionEvent.Interrupted)
        stopSelf()
        return false
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // The one-tap control closes its own task as soon as playback advances.
        // That handoff must not stop this session, even if Android reports it late.
        if (rootIntent?.component == ComponentName(this, LockedPlayActivity::class.java)) return
        coordinator.dispatch(InterventionEvent.Stop)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        controls.detach()
        releaseMedia()
        super.onDestroy()
    }

    companion object {
        internal const val LOCKED_TILE = "com.example.grounding.LOCKED_TILE"
        internal const val TAP = "com.example.grounding.TAP"
        private const val PLAY = "PLAY"
        private const val PAUSE = "PAUSE"
        private const val STOP = "STOP"
        private const val CHANNEL = "cove.audio"
        private const val PAUSE_WINDOW_MS = 5 * 60 * 1000L
    }
}
