package com.example.grounding.engine.detection

import com.example.grounding.core.model.SignalEvent
import kotlinx.coroutines.flow.Flow

/**
 * Single distribution point for normalized signal events (architecture spec §6.2).
 * Platform sources in :engine:sensors publish here; detection consumes [events].
 */
interface SignalBus {
    val events: Flow<SignalEvent>

    fun publish(event: SignalEvent)
}
