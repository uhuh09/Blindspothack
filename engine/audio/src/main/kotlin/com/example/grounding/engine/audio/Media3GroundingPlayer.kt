package com.example.grounding.engine.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.GroundingPlayer
import com.example.grounding.engine.safety.AudioConnection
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
    private var approved: AudioConnection? = null

    private fun devices() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.id }.toSet()

    private var baseline = emptySet<Int>()
    private val devicesChanged =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = checkOutput()

            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = checkOutput()
        }

    private fun checkOutput() {
        val callback = interrupt ?: return
        val output = approved ?: return
        if (devices() != baseline || !outputAllowed(output)) callback()
    }

    private fun outputAllowed(expected: AudioConnection): Boolean =
        expected.permitsPlayback(plan, routes.currentConnection(), routes.isCallActive())

    override val positionMs: Long get() =
        engine?.let {
            if (it.playbackState == Player.STATE_ENDED) plan.length else it.currentPosition
        } ?: 0
    override val playing get() = engine?.isPlaying == true

    override fun start(
        plan: CovePlan,
        fromMs: Long,
        expectedOutput: AudioConnection,
        interrupted: () -> Unit,
    ) {
        this.plan = plan
        interrupt = interrupted
        approved = expectedOutput
        // A fresh baseline alone could already describe a replacement headset or the speaker.
        check(outputAllowed(expectedOutput) && interrupt === interrupted)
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
        if (interrupt !== interrupted) return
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
        val resource = tracks[CovePlan.supportedDurations.indexOf(plan.duration)]
        // The stereo file already contains the ear responses. Keep Centered stable too.
        // The coordinator's explicit focus request above remains in charge.
        val attributes =
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .setSpatializationBehavior(C.SPATIALIZATION_BEHAVIOR_NEVER)
                .build()
        val player = ExoPlayer.Builder(context).setAudioAttributes(attributes, false).build()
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
        if (engine !== player) return
        player.prepare()
        check(devices() == baseline && outputAllowed(expectedOutput) && engine === player)
        player.play()
    }

    override fun say(prompt: Int) {
        if (!plan.voice || !playing) return
        val output = approved ?: return
        val callback = interrupt ?: return
        if (!outputAllowed(output) || devices() != baseline || callback !== interrupt) return callback()
        val anchor = listOf(R.raw.hands, R.raw.feet, R.raw.color)[plan.anchor.ordinal]
        val clip = listOf(R.raw.chime, anchor, R.raw.room, R.raw.finish)[prompt]
        guide?.release()
        guide = null
        val next = checkNotNull(MediaPlayer.create(context, clip)) { "Guide clip unavailable" }
        guide = next
        next.setOnErrorListener { failed, _, _ ->
            if (guide === failed) callback()
            true
        }
        next.setVolume(plan.gain, plan.gain)
        if (devices() == baseline && outputAllowed(output) && guide === next && playing) {
            next.start()
        } else {
            callback()
        }
    }

    override fun stop() {
        interrupt = null
        approved = null
        audio.unregisterAudioDeviceCallback(devicesChanged)
        guide?.release()
        guide = null
        engine?.release()
        engine = null
        focus?.let { audio.abandonAudioFocusRequest(it) }
        focus = null
    }
}

/** The same selected connection must still be valid when the player is ready. */
internal fun AudioConnection.permitsPlayback(
    plan: CovePlan,
    current: AudioConnection,
    callActive: Boolean,
): Boolean {
    if (!plan.audible || callActive || this != current) return false
    if (plan.voice) return plan.voiceConnection == current.privateRevision
    return current.route.isPrivateHeadphones || current.route == AudioRoute.BUILT_IN_SPEAKER
}
