package com.example.grounding.engine.sensors

import android.content.Context
import com.example.grounding.engine.detection.SignalBus

/**
 * Accelerometer and gyroscope via SensorManager, using OS batching rather than
 * continuous high-rate polling (architecture spec §6.1). Roadmap phase 3.
 * Raw samples stay in bounded in-memory buffers and are never persisted.
 */
class MotionSignalSource(
    private val context: Context,
    private val bus: SignalBus,
) {
    fun start(): Unit = TODO("Roadmap phase 3")

    fun stop(): Unit = TODO("Roadmap phase 3")
}
