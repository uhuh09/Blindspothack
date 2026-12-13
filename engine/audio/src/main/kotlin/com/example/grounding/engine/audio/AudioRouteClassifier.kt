package com.example.grounding.engine.audio

import com.example.grounding.engine.safety.AudioRoute

/**
 * Platform-independent representation of an Android output device for unit-testable
 * route classification (architecture spec §11, docs/safety-and-privacy.md #14).
 */
internal data class OutputDeviceDescriptor(
    val type: Int,
    /**
     * True only when an external Bluetooth device has been verified as private headphones
     * rather than car audio or a shared speaker. Unverified A2DP defaults to false.
     */
    val isVerifiedPrivateBluetoothHeadphones: Boolean = false,
)

/**
 * Classifies Android [android.media.AudioDeviceInfo] output types conservatively:
 * anything not clearly private headphones resolves to [AudioRoute.SHARED_OR_UNKNOWN]
 * or [AudioRoute.BUILT_IN_SPEAKER] (docs/safety-and-privacy.md #14).
 */
internal object AudioRouteClassifier {
    // Values from android.media.AudioDeviceInfo (API 29–35), mirrored as constants so
    // classification logic is unit-testable on the JVM without Robolectric.
    const val TYPE_BUILTIN_EARPIECE = 1
    const val TYPE_BUILTIN_SPEAKER = 2
    const val TYPE_WIRED_HEADSET = 3
    const val TYPE_WIRED_HEADPHONES = 4
    const val TYPE_BLUETOOTH_SCO = 7
    const val TYPE_BLUETOOTH_A2DP = 8
    const val TYPE_USB_HEADSET = 22
    const val TYPE_HEARING_AID = 23
    const val TYPE_BUILTIN_SPEAKER_SAFE = 24
    const val TYPE_BLE_HEADSET = 26
    const val TYPE_TELEPHONY = 18

    private val builtInDeviceTypes =
        setOf(
            TYPE_BUILTIN_EARPIECE,
            TYPE_BUILTIN_SPEAKER,
            TYPE_BUILTIN_SPEAKER_SAFE,
            TYPE_TELEPHONY,
        )

    private val wiredHeadphoneTypes =
        setOf(
            TYPE_WIRED_HEADSET,
            TYPE_WIRED_HEADPHONES,
            TYPE_USB_HEADSET,
        )

    private val explicitlyPrivateBluetoothTypes =
        setOf(
            TYPE_BLE_HEADSET,
            TYPE_HEARING_AID,
        )

    fun classify(
        devices: Collection<OutputDeviceDescriptor>,
        isCarMode: Boolean = false,
    ): AudioRoute {
        if (devices.isEmpty()) return AudioRoute.NONE
        if (isCarMode) return AudioRoute.SHARED_OR_UNKNOWN

        val externalDevices = devices.filterNot { it.type in builtInDeviceTypes }
        if (externalDevices.isEmpty()) {
            val hasSpeaker =
                devices.any { it.type == TYPE_BUILTIN_SPEAKER || it.type == TYPE_BUILTIN_SPEAKER_SAFE }
            return if (hasSpeaker) AudioRoute.BUILT_IN_SPEAKER else AudioRoute.NONE
        }

        // If any active external output is shared or unverified (e.g. car audio, BT speaker,
        // HDMI, USB speaker, SCO, or unverified A2DP), classify conservatively as not private.
        val hasSharedOrUnknownExternal = externalDevices.any { !isPrivateHeadphoneDevice(it) }
        if (hasSharedOrUnknownExternal) {
            return AudioRoute.SHARED_OR_UNKNOWN
        }

        if (externalDevices.any { it.type in wiredHeadphoneTypes }) {
            return AudioRoute.WIRED_HEADPHONES
        }
        return AudioRoute.BLUETOOTH_HEADPHONES
    }

    private fun isPrivateHeadphoneDevice(device: OutputDeviceDescriptor): Boolean =
        when (device.type) {
            in wiredHeadphoneTypes -> true
            in explicitlyPrivateBluetoothTypes -> true
            TYPE_BLUETOOTH_A2DP -> device.isVerifiedPrivateBluetoothHeadphones
            else -> false
        }
}
