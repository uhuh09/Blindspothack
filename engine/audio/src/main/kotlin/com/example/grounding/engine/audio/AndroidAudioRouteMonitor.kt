package com.example.grounding.engine.audio

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Observes output device changes via AudioManager (architecture spec §11).
 * Classify conservatively: anything not clearly private headphones is SHARED_OR_UNKNOWN.
 */
class AndroidAudioRouteMonitor(
    private val context: Context,
) : AudioRouteSource {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val output = MutableStateFlow(classify(audio))
    override val route: StateFlow<AudioRoute> get() {
        output.value = classify(audio)
        return output
    }

    init {
        audio.registerAudioDeviceCallback(
            object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                    output.value = classify(audio)
                }

                override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                    output.value = classify(audio)
                }
            },
            null,
        )
    }

    companion object {
        fun classify(audio: AudioManager): AudioRoute {
            if (audio.mode != AudioManager.MODE_NORMAL) return AudioRoute.NONE
            val devices = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).map { it.type }
            val other =
                devices -
                    setOf(
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
                        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
                        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
                        AudioDeviceInfo.TYPE_TELEPHONY,
                    )
            return when {
                other.isEmpty() -> AudioRoute.BUILT_IN_SPEAKER
                other.size == 1 &&
                    other.first() in
                    setOf(
                        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                        AudioDeviceInfo.TYPE_WIRED_HEADSET,
                        AudioDeviceInfo.TYPE_USB_HEADSET,
                    )
                -> AudioRoute.WIRED_HEADPHONES
                else -> AudioRoute.SHARED_OR_UNKNOWN
            }
        }
    }
}
