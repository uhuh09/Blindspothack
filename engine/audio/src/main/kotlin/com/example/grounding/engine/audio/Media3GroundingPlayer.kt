package com.example.grounding.engine.audio

import android.content.Context
import android.media.AudioRouting
import android.media.AudioTrack
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.engine.intervention.GroundingPlayer
import com.example.grounding.engine.safety.isPrivateHeadphones
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Callbacks emitted by [Media3GroundingPlayer] so the composition root can feed
 * platform playback events (completion, focus loss, becoming noisy) back into the coordinator.
 */
interface GroundingPlaybackCallbacks {
    fun requestPlaybackService(sessionId: String)

    fun onPlaybackStopped()

    fun onPlaybackCompleted(sessionId: String)

    fun onAudioGainPreviewFinished(sessionId: String, audible: Boolean)

    fun onPlaybackInterrupted(sessionId: String)

    fun onAudioBecomingNoisy(sessionId: String)
}

/**
 * Level 1 (stereo) and pre-rendered level 2 (binaural) playback of bundled assets
 * (architecture spec §7). Never raises system volume; starts at the user-previewed gain.
 */
class Media3GroundingPlayer(
    context: Context,
    private val routeMonitor: AndroidAudioRouteMonitor,
) : GroundingPlayer {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playingFlag = AtomicBoolean(false)

    @Volatile
    private var callbacks: GroundingPlaybackCallbacks? = null

    @Volatile
    private var activeSessionId: String? = null

    private var exoPlayer: ExoPlayer? = null
    private var playbackTrack: AudioTrack? = null
    private var privateDeviceId: Int? = null
    private var startedSessionId: String? = null
    private var playbackGain = PROVISIONAL_INITIAL_GAIN
    private var isGainPreview = false
    private var previewUnmutedAtMs: Long? = null

    val isPlaying: Boolean
        get() = playingFlag.get()

    fun setCallbacks(callbacks: GroundingPlaybackCallbacks?) {
        this.callbacks = callbacks
    }

    /**
     * Returns the shared [ExoPlayer] instance for [androidx.media3.session.MediaSession].
     * Must be called on the main thread.
     */
    fun requireMainThreadPlayer(): ExoPlayer {
        check(Looper.myLooper() == Looper.getMainLooper()) {
            "requireMainThreadPlayer() must be called on the main thread"
        }
        return getOrCreatePlayerLocked()
    }

    override fun start(
        sessionId: String,
        profile: GroundingProfile,
    ) {
        activeSessionId = sessionId
        callbacks?.requestPlaybackService(sessionId)
    }

    /** Called on the main thread after the playback service has entered the foreground. */
    fun beginForegroundPlayback(
        sessionId: String,
        profile: GroundingProfile,
        gain: Float,
        preview: Boolean,
    ) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (activeSessionId != sessionId || startedSessionId == sessionId) return
        if (!routeMonitor.currentRoute().isPrivateHeadphones || routeMonitor.isCallActive()) {
            callbacks?.onPlaybackInterrupted(sessionId)
            return
        }
        startedSessionId = sessionId
        isGainPreview = preview
        previewUnmutedAtMs = null
        playbackGain = if (gain.isFinite()) gain.coerceIn(0f, 1f) else 0f
        val asset =
            AudioAssetCatalog.assetFor(profile)
                ?: error("Profile $profile has no audio asset; use HapticPlayer for SILENT")
        val player = getOrCreatePlayerLocked()
        val spatializationBehavior =
            if (asset.isPrerenderedBinaural) {
                // Never enable OEM spatialization on top of pre-rendered binaural content (ADR 0005).
                C.SPATIALIZATION_BEHAVIOR_NEVER
            } else {
                C.SPATIALIZATION_BEHAVIOR_AUTO
            }
        val attributes =
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setSpatializationBehavior(spatializationBehavior)
                .build()

        playingFlag.set(true)
        // Handle audio focus automatically so incoming calls or navigation interrupt playback.
        player.setAudioAttributes(attributes, true)
        player.volume = 0f
        player.repeatMode =
            if (asset.loopDuringSession && !isGainPreview) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

        val uri = Uri.parse("android.resource://${appContext.packageName}/${asset.rawResId}")
        val mediaItem = MediaItem.Builder().setUri(uri)
        if (isGainPreview) {
            mediaItem.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder().setEndPositionMs(GAIN_PREVIEW_DURATION_MS).build(),
            )
        }
        player.setMediaItem(mediaItem.build())
        player.prepare()
        player.play()
    }

    override fun stop() {
        playingFlag.set(false)
        activeSessionId = null
        runOnMainThread {
            // A queued stop for an older session must not clear a replacement session.
            if (activeSessionId != null && startedSessionId == activeSessionId) return@runOnMainThread
            mainHandler.removeCallbacks(checkRoute)
            startedSessionId = null
            privateDeviceId = null
            playbackTrack?.removeOnRoutingChangedListener(routeListener)
            playbackTrack = null
            exoPlayer?.let { player ->
                // Immediate stop with no fade past a user stop (docs/safety-and-privacy.md #6).
                player.pause()
                player.stop()
                player.clearMediaItems()
            }
            callbacks?.onPlaybackStopped()
        }
    }

    private val routeListener =
        AudioRouting.OnRoutingChangedListener { routing ->
            if (routing === playbackTrack) verifyPlaybackRoute()
        }

    private val checkRoute = Runnable { verifyPlaybackRoute() }

    private fun verifyPlaybackRoute() {
        val sessionId = activeSessionId ?: return
        if (startedSessionId != sessionId) return
        val track = playbackTrack ?: return
        if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
            // The renderer and the application looper can observe startup in either order.
            // Retry the muted track once it is running even on devices without an initial route callback.
            mainHandler.removeCallbacks(checkRoute)
            mainHandler.postDelayed(checkRoute, 50L)
            return
        }
        val device = track.routedDevice
        if (device == null || !routeMonitor.classifyPlaybackDevice(device).isPrivateHeadphones ||
            (privateDeviceId != null && device.id != privateDeviceId) ||
            (android.os.Build.VERSION.SDK_INT >= 33 && !routeMonitor.currentRoute().isPrivateHeadphones)
        ) {
            exoPlayer?.volume = 0f
            callbacks?.onAudioBecomingNoisy(sessionId)
        } else {
            privateDeviceId = device.id
            exoPlayer?.let { player ->
                if (isGainPreview && previewUnmutedAtMs == null) previewUnmutedAtMs = player.currentPosition
                player.volume = playbackGain
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun getOrCreatePlayerLocked(): ExoPlayer {
        exoPlayer?.let { return it }
        val renderers =
            object : DefaultRenderersFactory(appContext) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioTrackProvider { config, attributes, id ->
                            val sessionId = activeSessionId
                            val provider = DefaultAudioSink.AudioTrackProvider.DEFAULT
                            val track = provider.getAudioTrack(config, attributes, id)
                            mainHandler.post {
                                if (sessionId != null && activeSessionId == sessionId &&
                                    track.state == AudioTrack.STATE_INITIALIZED
                                ) {
                                    playbackTrack?.removeOnRoutingChangedListener(routeListener)
                                    playbackTrack = track
                                    track.addOnRoutingChangedListener(routeListener, mainHandler)
                                    verifyPlaybackRoute()
                                }
                            }
                            track
                        }
                        .build()
            }
        val created =
            ExoPlayer.Builder(appContext, renderers)
                .setHandleAudioBecomingNoisy(true)
                .build()
        created.addListener(playerListener)
        created.addListener(
            FocusLossListener {
                val sessionId = activeSessionId
                if (sessionId != null && sessionId == startedSessionId) {
                    created.pause()
                    callbacks?.onPlaybackInterrupted(sessionId)
                }
            },
        )
        exoPlayer = created
        return created
    }

    private val playerListener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) verifyPlaybackRoute()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val sessionId = activeSessionId ?: return
                if (playbackState == Player.STATE_ENDED) {
                    if (sessionId != startedSessionId) return
                    playingFlag.set(false)
                    activeSessionId = null
                    if (isGainPreview) {
                        val audible = previewUnmutedAtMs?.let { unmutedAt ->
                            (exoPlayer?.currentPosition ?: 0L) - unmutedAt >= MIN_UNMUTED_PREVIEW_MS
                        } ?: false
                        callbacks?.onAudioGainPreviewFinished(sessionId, audible)
                    } else {
                        callbacks?.onPlaybackCompleted(sessionId)
                    }
                }
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                val sessionId = activeSessionId ?: return
                if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY) {
                    playingFlag.set(false)
                    activeSessionId = null
                    callbacks?.onAudioBecomingNoisy(sessionId)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val sessionId = activeSessionId ?: return
                playingFlag.set(false)
                activeSessionId = null
                callbacks?.onPlaybackInterrupted(sessionId)
            }
        }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        private const val GAIN_PREVIEW_DURATION_MS = 4_000L
        private const val MIN_UNMUTED_PREVIEW_MS = 1_000L
        /** Provisional player gain; never modifies system media volume (architecture spec §11). */
        const val PROVISIONAL_INITIAL_GAIN: Float = 0.65f
    }
}

/** Media3 reports transient loss through suppression while playWhenReady remains true. */
internal class FocusLossListener(private val interrupt: () -> Unit) : Player.Listener {
    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) interrupt()
    }

    override fun onPlayWhenReadyChanged(
        playWhenReady: Boolean,
        reason: Int,
    ) {
        if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) interrupt()
    }
}
