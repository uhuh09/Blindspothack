package com.example.grounding.engine.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import com.example.grounding.engine.intervention.HapticPlayer

class VibratorHapticPlayer(
    context: Context,
) : HapticPlayer {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Vibrator::class.java)

    override fun tap() {
        if (vibrator?.hasVibrator() == true) vibrator.vibrate(VibrationEffect.createOneShot(26, 65))
    }

    override fun stop() {
        vibrator?.cancel()
    }
}
