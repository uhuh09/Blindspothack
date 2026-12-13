package com.example.grounding.engine.audio

import com.example.grounding.engine.safety.AudioRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class AudioRouteClassifierTest {
    private val builtInSpeaker = OutputDeviceDescriptor(AudioRouteClassifier.TYPE_BUILTIN_SPEAKER)
    private val builtInEarpiece = OutputDeviceDescriptor(AudioRouteClassifier.TYPE_BUILTIN_EARPIECE)

    @Test
    fun `empty device list resolves to NONE`() {
        assertEquals(AudioRoute.NONE, AudioRouteClassifier.classify(emptyList()))
    }

    @Test
    fun `only built-in speaker and earpiece resolve to BUILT_IN_SPEAKER`() {
        val route = AudioRouteClassifier.classify(listOf(builtInEarpiece, builtInSpeaker))
        assertEquals(AudioRoute.BUILT_IN_SPEAKER, route)
    }

    @Test
    fun `wired headphones alongside built-in speaker resolve to WIRED_HEADPHONES`() {
        val wired = OutputDeviceDescriptor(AudioRouteClassifier.TYPE_WIRED_HEADPHONES)
        val route = AudioRouteClassifier.classify(listOf(builtInEarpiece, builtInSpeaker, wired))
        assertEquals(AudioRoute.WIRED_HEADPHONES, route)
    }

    @Test
    fun `wired headset and USB headset resolve to WIRED_HEADPHONES`() {
        assertEquals(
            AudioRoute.WIRED_HEADPHONES,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(AudioRouteClassifier.TYPE_WIRED_HEADSET)),
            ),
        )
        assertEquals(
            AudioRoute.WIRED_HEADPHONES,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(AudioRouteClassifier.TYPE_USB_HEADSET)),
            ),
        )
    }

    @Test
    fun `BLE headset and hearing aid resolve to BLUETOOTH_HEADPHONES`() {
        assertEquals(
            AudioRoute.BLUETOOTH_HEADPHONES,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(AudioRouteClassifier.TYPE_BLE_HEADSET)),
            ),
        )
        assertEquals(
            AudioRoute.BLUETOOTH_HEADPHONES,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(AudioRouteClassifier.TYPE_HEARING_AID)),
            ),
        )
    }

    @Test
    fun `unverified bluetooth A2DP resolves conservatively to SHARED_OR_UNKNOWN`() {
        val a2dp =
            OutputDeviceDescriptor(
                type = AudioRouteClassifier.TYPE_BLUETOOTH_A2DP,
                isVerifiedPrivateBluetoothHeadphones = false,
            )
        assertEquals(
            AudioRoute.SHARED_OR_UNKNOWN,
            AudioRouteClassifier.classify(listOf(builtInSpeaker, a2dp)),
        )
    }

    @Test
    fun `verified bluetooth A2DP resolves to BLUETOOTH_HEADPHONES when not in car mode`() {
        val a2dpHeadphones =
            OutputDeviceDescriptor(
                type = AudioRouteClassifier.TYPE_BLUETOOTH_A2DP,
                isVerifiedPrivateBluetoothHeadphones = true,
            )
        assertEquals(
            AudioRoute.BLUETOOTH_HEADPHONES,
            AudioRouteClassifier.classify(listOf(builtInSpeaker, a2dpHeadphones), isCarMode = false),
        )
    }

    @Test
    fun `car mode always forces SHARED_OR_UNKNOWN even with bluetooth headset`() {
        val bleHeadset = OutputDeviceDescriptor(AudioRouteClassifier.TYPE_BLE_HEADSET)
        assertEquals(
            AudioRoute.SHARED_OR_UNKNOWN,
            AudioRouteClassifier.classify(listOf(builtInSpeaker, bleHeadset), isCarMode = true),
        )
    }

    @Test
    fun `bluetooth SCO and unknown external outputs resolve to SHARED_OR_UNKNOWN`() {
        assertEquals(
            AudioRoute.SHARED_OR_UNKNOWN,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(AudioRouteClassifier.TYPE_BLUETOOTH_SCO)),
            ),
        )
        // TYPE_HDMI = 9
        assertEquals(
            AudioRoute.SHARED_OR_UNKNOWN,
            AudioRouteClassifier.classify(
                listOf(builtInSpeaker, OutputDeviceDescriptor(type = 9)),
            ),
        )
    }
}
