package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import com.example.grounding.engine.safety.SafetyPolicyConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Single source of truth for intervention state (architecture spec §9). UI, notification,
 * watch and playback all observe [state]; none of them own it.
 */
interface InterventionCoordinator {
    val state: StateFlow<InterventionState>

    /** Output mode currently active when [state] is [InterventionState.Active], or null otherwise. */
    val activeOutput: StateFlow<AllowedOutput?>

    /** Last reason a user-initiated start or accepted offer was blocked, if any. */
    val lastBlockReason: StateFlow<BlockReason?>

    fun dispatch(event: InterventionEvent)
}

class DefaultInterventionCoordinator(
    private val safetyGate: SafetyGate,
    private val player: GroundingPlayer,
    private val haptics: HapticPlayer,
    private val clock: MonotonicClock,
    private val cooldownDurationMs: Long = SafetyPolicyConfig.PROVISIONAL_COOLDOWN_MS,
    private val defaultOfferProfile: GroundingProfile = GroundingProfile.STANDARD,
    private val sessionIdGenerator: () -> String = defaultSessionIdGenerator(),
    private val onTransition: (
        from: InterventionState,
        event: InterventionEvent,
        to: InterventionState,
    ) -> Unit = { _, _, _ -> },
) : InterventionCoordinator {
    init {
        require(cooldownDurationMs >= 0L) { "cooldownDurationMs must be non-negative" }
    }

    private val lock = Any()
    private val outputLock = Any()
    private val preemptionEpoch = AtomicLong(0L)
    private var monitoringArmed: Boolean = false

    private val _state = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val state: StateFlow<InterventionState> = _state.asStateFlow()

    private val _activeOutput = MutableStateFlow<AllowedOutput?>(null)
    override val activeOutput: StateFlow<AllowedOutput?> = _activeOutput.asStateFlow()

    private val _lastBlockReason = MutableStateFlow<BlockReason?>(null)
    override val lastBlockReason: StateFlow<BlockReason?> = _lastBlockReason.asStateFlow()

    override fun dispatch(event: InterventionEvent) {
        // Stop and route loss pre-empt any in-flight playback command immediately (architecture spec §9).
        if (event is InterventionEvent.Stop || event is InterventionEvent.RouteLost) {
            synchronized(outputLock) { preemptionEpoch.incrementAndGet() }
        }

        val dispatchEpoch = preemptionEpoch.get()
        synchronized(lock) {
            when (event) {
                is InterventionEvent.ManualStart -> handleManualStart(event, dispatchEpoch)
                is InterventionEvent.CandidateDetected -> handleCandidateDetected(event)
                InterventionEvent.OfferAccepted -> handleOfferAccepted(event, dispatchEpoch)
                InterventionEvent.OfferDismissed,
                InterventionEvent.OfferExpired,
                -> handleOfferEnded(event)

                InterventionEvent.Stop,
                InterventionEvent.RouteLost,
                InterventionEvent.Interrupted,
                InterventionEvent.SessionCompleted,
                -> handleActiveTermination(event)

                is InterventionEvent.PhaseChanged -> handlePhaseChanged(event)
                InterventionEvent.OutcomeSubmitted,
                InterventionEvent.OutcomeSkipped,
                -> handleOutcomeFinished(event)

                InterventionEvent.MonitoringEnabled -> handleMonitoringEnabled(event)
                InterventionEvent.MonitoringDisabled -> handleMonitoringDisabled(event)
                InterventionEvent.CooldownElapsed -> handleCooldownElapsed(event)
                InterventionEvent.ClearBlockReason -> _lastBlockReason.value = null
            }
        }
    }

    private fun handleManualStart(
        event: InterventionEvent.ManualStart,
        startEpoch: Long,
    ) {
        require(event.source != InitiationSource.AUTOMATIC_OFFER) {
            "ManualStart cannot use AUTOMATIC_OFFER initiation source"
        }
        val current = _state.value
        if (current is InterventionState.Active || current is InterventionState.Evaluating) {
            return
        }

        transitionTo(InterventionState.Evaluating, event)

        val decision = safetyGate.evaluate(InterventionRequest(event.source, event.profile))
        if (preemptionEpoch.get() != startEpoch) {
            // A Stop or RouteLost arrived during safety evaluation; abort starting playback.
            stopAllOutputs()
            transitionTo(restoreRestingState(current), event)
            return
        }

        when (decision) {
            is SafetyDecision.Allow ->
                startAuthorizedSession(
                    event.profile,
                    decision.output,
                    event,
                    startEpoch,
                    current,
                )
            is SafetyDecision.Block -> {
                _lastBlockReason.value = decision.reason
                transitionTo(restoreRestingState(current), event)
            }
        }
    }

    private fun handleCandidateDetected(event: InterventionEvent.CandidateDetected) {
        if (_state.value !is InterventionState.Monitoring) return

        transitionTo(InterventionState.Evaluating, event)

        // Automatic offers in initial releases are discreet check-in offers, never spoken audio.
        val decision =
            safetyGate.evaluate(
                InterventionRequest(
                    initiation = InitiationSource.AUTOMATIC_OFFER,
                    profile = GroundingProfile.SILENT,
                ),
            )
        when (decision) {
            is SafetyDecision.Allow -> transitionTo(InterventionState.Offered(event.candidate), event)
            is SafetyDecision.Block -> transitionTo(newCooldown(), event)
        }
    }

    private fun handleOfferAccepted(
        event: InterventionEvent,
        startEpoch: Long,
    ) {
        if (_state.value !is InterventionState.Offered) return

        // Recheck safety before starting playback (architecture spec §9).
        val decision =
            safetyGate.evaluate(
                InterventionRequest(
                    initiation = InitiationSource.NOTIFICATION,
                    profile = defaultOfferProfile,
                ),
            )
        if (preemptionEpoch.get() != startEpoch) {
            stopAllOutputs()
            transitionTo(newCooldown(), event)
            return
        }

        when (decision) {
            is SafetyDecision.Allow ->
                startAuthorizedSession(
                    defaultOfferProfile,
                    decision.output,
                    event,
                    startEpoch,
                    _state.value,
                )
            is SafetyDecision.Block -> {
                _lastBlockReason.value = decision.reason
                transitionTo(newCooldown(), event)
            }
        }
    }

    private fun handleOfferEnded(event: InterventionEvent) {
        if (_state.value !is InterventionState.Offered) return
        transitionTo(newCooldown(), event)
    }

    private fun handleActiveTermination(event: InterventionEvent) {
        if (event is InterventionEvent.Stop || event is InterventionEvent.RouteLost) {
            // Always stop outputs defensively, even outside Active.
            stopAllOutputs()
        }
        if (_state.value !is InterventionState.Active) return

        stopAllOutputs()
        transitionTo(InterventionState.OutcomeCheck, event)
    }

    private fun handlePhaseChanged(event: InterventionEvent.PhaseChanged) {
        val current = _state.value as? InterventionState.Active ?: return
        if (current.sessionId != event.sessionId || current.phase == event.phase) return
        transitionTo(current.copy(phase = event.phase), event)
    }

    private fun handleOutcomeFinished(event: InterventionEvent) {
        if (_state.value !is InterventionState.OutcomeCheck) return
        transitionTo(newCooldown(), event)
    }

    private fun handleMonitoringEnabled(event: InterventionEvent) {
        monitoringArmed = true
        if (_state.value is InterventionState.Idle) {
            transitionTo(InterventionState.Monitoring, event)
        }
    }

    private fun handleMonitoringDisabled(event: InterventionEvent) {
        monitoringArmed = false
        when (_state.value) {
            InterventionState.Monitoring,
            is InterventionState.Offered,
            is InterventionState.Cooldown,
            -> transitionTo(InterventionState.Idle, event)

            InterventionState.Idle,
            InterventionState.Evaluating,
            is InterventionState.Active,
            InterventionState.OutcomeCheck,
            -> Unit
        }
    }

    private fun handleCooldownElapsed(event: InterventionEvent) {
        val cooldown = _state.value as? InterventionState.Cooldown ?: return
        if (clock.nowMs() < cooldown.untilMs) return
        val next = if (monitoringArmed) InterventionState.Monitoring else InterventionState.Idle
        transitionTo(next, event)
    }

    private fun startAuthorizedSession(
        profile: GroundingProfile,
        output: AllowedOutput,
        event: InterventionEvent,
        startEpoch: Long,
        previous: InterventionState,
    ) {
        val sessionId = sessionIdGenerator()
        if (preemptionEpoch.get() != startEpoch) {
            transitionTo(
                if (previous is InterventionState.Offered) newCooldown() else restoreRestingState(previous),
                event,
            )
            return
        }
        _lastBlockReason.value = null
        _activeOutput.value = output
        transitionTo(
            InterventionState.Active(
                sessionId = sessionId,
                profile = profile,
                phase = GroundingPhase.ARRIVAL,
            ),
            event,
        )
        synchronized(outputLock) {
            if (startEpoch != preemptionEpoch.get() || _state.value !is InterventionState.Active) return
            when (output) {
                AllowedOutput.AUDIO -> player.start(sessionId, profile)
                AllowedOutput.HAPTICS_ONLY -> haptics.start(GroundingProtocol.hapticPatternFor(profile))
            }
        }
    }

    private fun stopAllOutputs() {
        _activeOutput.value = null
        player.stop()
        haptics.stop()
    }

    private fun newCooldown(): InterventionState.Cooldown =
        InterventionState.Cooldown(untilMs = clock.nowMs() + cooldownDurationMs)

    private fun restoreRestingState(previous: InterventionState): InterventionState =
        when {
            previous is InterventionState.Cooldown && clock.nowMs() < previous.untilMs -> previous
            monitoringArmed -> InterventionState.Monitoring
            else -> InterventionState.Idle
        }

    private fun transitionTo(
        next: InterventionState,
        event: InterventionEvent,
    ) {
        val previous = _state.value
        _state.value = next
        onTransition(previous, event, next)
    }

    companion object {
        private fun defaultSessionIdGenerator(): () -> String {
            val counter = AtomicLong(0L)
            return { "session-${counter.incrementAndGet()}" }
        }
    }
}
