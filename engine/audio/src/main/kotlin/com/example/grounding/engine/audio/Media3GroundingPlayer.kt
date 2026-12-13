package com.example.grounding.engine.audio

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.engine.intervention.GroundingPlayer
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Callbacks emitted by [Media3GroundingPlayer] so the composition root can feed
 * platform playback events (completion, focus loss, becoming noisy) back into the coordinator.
 */
interface GroundingPlaybackCallbacks {
    fun onPlaybackStarted(
        sessionId: String,
        profile: GroundingProfile,
    )

    fun onPlaybackStopped()

    fun onPlaybackCompleted(sessionId: String)

    fun onPlaybackInterrupted(sessionId: String)

    fun onAudioBecomingNoisy(sessionId: String)
}

/**
 * Level 1 (stereo) and pre-rendered level 2 (binaural) playback of bundled assets
 * (architecture spec §7). Never raises system volume; starts at the user-previewed gain.
 */
class Media3GroundingPlayer(
    context: Context,
    /** Provisional initial player gain (0..1); never adjusts system media volume (rule #7). */
    private val initialGain: Float = PROVISIONAL_INITIAL_GAIN,
) : GroundingPlayer {
    init {
        require(initialGain in 0f..1f) { "initialGain must be in 0..1" }
    }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playingFlag = AtomicBoolean(false)

    @Volatile
    private var callbacks: GroundingPlaybackCallbacks? = null

    @Volatile
    private var activeSessionId: String? = null

    private var exoPlayer: ExoPlayer? = null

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
        val asset =
            AudioAssetCatalog.assetFor(profile)
                ?: error("Profile $profile has no audio asset; use HapticPlayer for SILENT")
        runOnMainThread {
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

            activeSessionId = sessionId
            playingFlag.set(true)
            // Handle audio focus automatically so incoming calls or navigation interrupt playback.
            player.setAudioAttributes(attributes, true)
            player.volume = initialGain
            player.repeatMode = if (asset.loopDuringSession) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF

            val uri = Uri.parse("android.resource://${appContext.packageName}/${asset.rawResId}")
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
            player.play()

            callbacks?.onPlaybackStarted(sessionId, profile)
        }
    }

    override fun stop() {
        playingFlag.set(false)
        activeSessionId = null
        runOnMainThread {
            exoPlayer?.let { player ->
                // Immediate stop with no fade past a user stop (docs/safety-and-privacy.md #6).
                player.stop()
                player.clearMediaItems()
            }
            callbacks?.onPlaybackStopped()
        }
    }

    private fun getOrCreatePlayerLocked(): ExoPlayer {
        exoPlayer?.let { return it }
        val created =
            ExoPlayer.Builder(appContext)
                .setHandleAudioBecomingNoisy(true)
                .build()
        created.addListener(playerListener)
        exoPlayer = created
        return created
    }

    private val playerListener =
        object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val sessionId = activeSessionId ?: return
                if (playbackState == Player.STATE_ENDED) {
                    playingFlag.set(false)
                    activeSessionId = null
                    callbacks?.onPlaybackCompleted(sessionId)
                }
            }

            override fun onPlayWhenReadyChanged(
                playWhenReady: Boolean,
                reason: Int,
            ) {
                val sessionId = activeSessionId ?: return
                if (!playWhenReady) {
                    when (reason) {
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> {
                            playingFlag.set(false)
                            activeSessionId = null
                            callbacks?.onAudioBecomingNoisy(sessionId)
                        }
                        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS -> {
                            playingFlag.set(false)
                            activeSessionId = null
                            callbacks?.onPlaybackInterrupted(sessionId)
                        }
                    }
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
        /** Provisional player gain; never modifies system media volume (architecture spec §11). */
        const val PROVISIONAL_INITIAL_GAIN: Float = 0.65f
    }
}
