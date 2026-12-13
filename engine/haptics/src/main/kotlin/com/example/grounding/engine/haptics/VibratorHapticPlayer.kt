package com.example.grounding.engine.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.example.grounding.engine.intervention.HapticPattern
import com.example.grounding.engine.intervention.HapticPlayer

/** Predictable, low-amplitude patterns via VibratorManager (architecture spec §2, §11). */
class VibratorHapticPlayer(
    context: Context,
) : HapticPlayer {
    private val appContext = context.applicationContext

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    override fun start(pattern: HapticPattern) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return

        val spec = HapticWaveformSpec.forPattern(pattern)
        val effect =
            if (vib.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(spec.timingsMs, spec.amplitudes, spec.repeatIndex)
            } else {
                // Safe fallback for motors without amplitude control: keep the same slow,
                // predictable pulse/rest cadence with alternating pause/vibrate timings.
                VibrationEffect.createWaveform(
                    longArrayOf(0L, spec.timingsMs[0], spec.timingsMs[1]),
                    // repeat=
                    1,
                )
            }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attributes =
                VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_MEDIA)
                    .build()
            vib.vibrate(effect, attributes)
        } else {
            vib.vibrate(effect)
        }
    }

    override fun stop() {
        vibrator?.cancel()
    }
}
