package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.engine.safety.SafetyGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for intervention state (architecture spec §9). UI, notification,
 * watch and playback all observe [state]; none of them own it.
 */
interface InterventionCoordinator {
    val state: StateFlow<InterventionState>

    fun dispatch(event: InterventionEvent)
}

class DefaultInterventionCoordinator(
    private val safetyGate: SafetyGate,
    private val player: GroundingPlayer,
    private val haptics: HapticPlayer,
    private val clock: MonotonicClock,
) : InterventionCoordinator {
    private val _state = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val state: StateFlow<InterventionState> = _state.asStateFlow()

    override fun dispatch(event: InterventionEvent): Unit =
        TODO("Roadmap phase 1: serialized transition table from architecture spec §9")
}
