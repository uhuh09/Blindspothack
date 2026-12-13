package com.example.grounding.engine.audio

import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import com.example.grounding.engine.safety.AudioConnection
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource

/**
 * Observes output device changes via [AudioManager] (architecture spec §11).
 * Classifies conservatively: anything not clearly private headphones is [AudioRoute.SHARED_OR_UNKNOWN].
 */
class AndroidAudioRouteMonitor(
    context: Context,
) : AudioRouteSource {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)
    private val uiModeManager = appContext.getSystemService(UiModeManager::class.java)

    private val mediaAttributes: AudioAttributes =
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    private val outputs = AudioConnectionTracker()
    override val connection = outputs.connection

    private val deviceCallback =
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                refreshRoute()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                outputs.removed(removedDevices.map { it.id })
                refreshRoute()
            }
        }

    private val noisyReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context?,
                intent: Intent?,
            ) {
                if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                    // A route query can still return the old headphones during disconnection.
                    outputs.update(AudioRoute.SHARED_OR_UNKNOWN)
                }
            }
        }

    init {
        refreshRoute()
        audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(noisyReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(noisyReceiver, filter)
        }
    }

    /** Returns true when the platform reports an active voice/VoIP call or ringtone. */
    fun isCallActive(): Boolean {
        val mode = audioManager?.mode ?: return false
        return mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION ||
            mode == AudioManager.MODE_RINGTONE ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && mode == AudioManager.MODE_CALL_SCREENING)
    }

    /** Returns true when system media audio is active (excluding our own player when caller checks it). */
    fun isSystemMusicActive(): Boolean = audioManager?.isMusicActive == true

    override fun currentConnection(): AudioConnection =
        try {
            currentClassifiedRoute()
        } catch (_: SecurityException) {
            outputs.update(AudioRoute.SHARED_OR_UNKNOWN)
        }

    private fun refreshRoute() {
        currentConnection()
    }

    // Before API 33 a media track must be playing for getRoutedDevice() to be valid.
    // Query a short-lived PCM track with no samples queued. It emits no sound and is
    // released before returning. An unavailable route is ineligible for playback.
    private fun legacyMediaOutput(): AudioDeviceInfo? {
        val format =
            AudioFormat
                .Builder()
                .setSampleRate(48_000)
                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
        val minBytes = AudioTrack.getMinBufferSize(format.sampleRate, format.channelMask, format.encoding)
        if (minBytes <= 0) return null
        return try {
            val track =
                AudioTrack
                    .Builder()
                    .setAudioAttributes(mediaAttributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(minBytes)
                    .build()
            try {
                track.play()
                track.routedDevice
            } finally {
                track.release()
            }
        } catch (_: UnsupportedOperationException) {
            null
        } catch (_: IllegalStateException) {
            null
        }
    }

    fun classifyPlaybackDevice(device: AudioDeviceInfo?): AudioRoute =
        AudioRouteClassifier.classify(
            listOfNotNull(device?.let { OutputDeviceDescriptor(it.type) }),
            isCarMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR,
        )

    private fun currentClassifiedRoute(): AudioConnection {
        val manager = audioManager ?: return outputs.update(AudioRoute.NONE)
        val isCarMode = uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_CAR

        val devices: List<AudioDeviceInfo> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                manager.getAudioDevicesForAttributes(mediaAttributes)
            } else {
                listOfNotNull(legacyMediaOutput())
            }

        val descriptors =
            devices.map { info ->
                OutputDeviceDescriptor(
                    type = info.type,
                    // Without BLUETOOTH_CONNECT permission we cannot distinguish A2DP car speakers
                    // from A2DP headphones, so unverified A2DP stays conservative (rule #14).
                    isVerifiedPrivateBluetoothHeadphones = false,
                )
            }
        return outputs.update(
            AudioRouteClassifier.classify(descriptors, isCarMode = isCarMode),
            devices.map { it.id }.toSet(),
        )
    }
}
