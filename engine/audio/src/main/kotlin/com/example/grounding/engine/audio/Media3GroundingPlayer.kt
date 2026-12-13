package com.example.grounding.engine.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.GroundingPlayer
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.isPrivateHeadphones

/** The same offline score as iOS, encoded as AAC. Guide clips are separately gated. */
class Media3GroundingPlayer(
    private val context: Context,
    private val routes: AndroidAudioRouteMonitor,
    private val foreground: () -> Unit,
) : GroundingPlayer {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var engine: ExoPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var guide: MediaPlayer? = null
    private var plan = CovePlan()
    private var interrupt: (() -> Unit)? = null

    private fun devices() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()

    private var baseline = emptySet<Int>()
    private val devicesChanged =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = checkOutput()

            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = checkOutput()
        }

    private fun checkOutput() {
        if (devices() != baseline) interrupt?.invoke()
    }

    override val positionMs: Long get() =
        engine?.let {
            if (it.playbackState == Player.STATE_ENDED) plan.length else it.currentPosition
        } ?: 0
    override val playing get() = engine?.isPlaying == true

    override fun start(
        plan: CovePlan,
        fromMs: Long,
        interrupted: () -> Unit,
    ) {
        this.plan = plan
        interrupt = interrupted
        val output = routes.currentRoute()
        check(
            !routes.isCallActive() &&
                (output.isPrivateHeadphones || (!plan.voice && output == AudioRoute.BUILT_IN_SPEAKER)),
        )
        baseline = devices()
        audio.registerAudioDeviceCallback(devicesChanged, null)
        val request =
            AudioFocusRequest
                .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setOnAudioFocusChangeListener { if (it < 0) interrupted() }
                .setWillPauseWhenDucked(true)
                .build()
        focus = request
        check(audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
        val spatial = plan.mode == SoundMode.SPATIAL
        val tracks =
            when {
                plan.voice && spatial ->
                    listOf(
                        R.raw.cove_30_spatial_guided,
                        R.raw.cove_90_spatial_guided,
                        R.raw.cove_180_spatial_guided,
                    )
                plan.voice ->
                    listOf(
                        R.raw.cove_30_centered_guided,
                        R.raw.cove_90_centered_guided,
                        R.raw.cove_180_centered_guided,
                    )
                spatial ->
                    listOf(
                        R.raw.cove_30_spatial_plain,
                        R.raw.cove_90_spatial_plain,
                        R.raw.cove_180_spatial_plain,
                    )
                else ->
                    listOf(
                        R.raw.cove_30_centered_plain,
                        R.raw.cove_90_centered_plain,
                        R.raw.cove_180_centered_plain,
                    )
            }
        val resource = tracks[listOf(30, 90, 180).indexOf(plan.duration)]
        val player = ExoPlayer.Builder(context).build()
        engine = player
        player.addListener(
            object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) = interrupted()

                override fun onPlayWhenReadyChanged(
                    playWhenReady: Boolean,
                    reason: Int,
                ) {
                    if (!playWhenReady &&
                        reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                    ) {
                        interrupted()
                    }
                }
            },
        )
        player.setHandleAudioBecomingNoisy(true)
        player.volume = plan.gain
        player.setMediaItem(MediaItem.fromUri(Uri.parse("android.resource://${context.packageName}/$resource")), fromMs)
        foreground()
        player.prepare()
        player.play()
    }

    override fun say(prompt: Int) {
        if (!plan.voice || !playing) return
        if (!routes.currentRoute().isPrivateHeadphones || routes.isCallActive() || devices() != baseline) {
            interrupt?.invoke()
            return
        }
        val anchor = listOf(R.raw.hands, R.raw.feet, R.raw.color)[plan.anchor.ordinal]
        val clip = listOf(R.raw.chime, anchor, R.raw.room, R.raw.finish)[prompt]
        guide?.release()
        guide = MediaPlayer.create(context, clip)
        guide?.setVolume(plan.gain, plan.gain)
        if (routes.currentRoute().isPrivateHeadphones && !routes.isCallActive()) {
            guide?.start()
        } else {
            interrupt?.invoke()
        }
    }

    override fun stop() {
        interrupt = null
        audio.unregisterAudioDeviceCallback(devicesChanged)
        guide?.release()
        guide = null
        engine?.release()
        engine = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }
}
