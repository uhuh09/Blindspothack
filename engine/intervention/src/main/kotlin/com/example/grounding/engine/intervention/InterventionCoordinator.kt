package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.UserPreferences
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
    private val defaultOfferProfileProvider: () -> GroundingProfile = { GroundingProfile.STANDARD },
    private val sessionIdGenerator: () -> String = defaultSessionIdGenerator(),
    private val observer: InterventionObserver = InterventionObserver.NoOp,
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
    private var finishPreview: ((InterventionEvent, Boolean) -> Unit)? = null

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
                is InterventionEvent.PreviewAudioGain -> handlePreviewAudioGain(event, dispatchEpoch)
                is InterventionEvent.AudioGainPreviewFinished -> {
                    val active = _state.value as? InterventionState.Active
                    if (active?.sessionId == event.sessionId && active.previewGain != null) {
                        endPreview(event, event.audible)
                    }
                }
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
                is InterventionEvent.OutcomeSubmitted -> handleOutcomeSubmitted(event)
                InterventionEvent.OutcomeSkipped -> handleOutcomeSkipped(event)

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
                    profile = event.profile,
                    initiationSource = event.source,
                    output = decision.output,
                    event = event,
                    startEpoch = startEpoch,
                    previous = current,
                )

            is SafetyDecision.Block -> {
                _lastBlockReason.value = decision.reason
                observer.onInterventionBlocked(event.profile, event.source, decision.reason)
                transitionTo(restoreRestingState(current), event)
            }
        }
    }

    private fun handlePreviewAudioGain(event: InterventionEvent.PreviewAudioGain, startEpoch: Long) {
        val previous = _state.value
        if (previous !is InterventionState.Idle &&
            previous !is InterventionState.Cooldown &&
            previous !is InterventionState.Monitoring
        ) {
            event.onFinished(false)
            return
        }
        val audioAllowed =
            event.gain in UserPreferences.MIN_AUDIO_GAIN..UserPreferences.MAX_AUDIO_GAIN &&
                safetyGate.evaluate(InterventionRequest(InitiationSource.APP, event.profile)) ==
                SafetyDecision.Allow(AllowedOutput.AUDIO)
        if (!audioAllowed) {
            event.onFinished(false)
            return
        }
        val sessionId = sessionIdGenerator()
        synchronized(outputLock) {
            if (startEpoch != preemptionEpoch.get()) {
                event.onFinished(false)
                return
            }
            finishPreview = { finishedEvent, audible ->
                transitionTo(restoreRestingState(previous), finishedEvent)
                event.onFinished(audible)
            }
            _activeOutput.value = AllowedOutput.AUDIO
            transitionTo(
                InterventionState.Active(sessionId, event.profile, GroundingPhase.ARRIVAL, previewGain = event.gain),
                event,
            )
            if (startEpoch == preemptionEpoch.get() && finishPreview != null) {
                player.start(sessionId, event.profile)
            }
        }
    }

    private fun endPreview(event: InterventionEvent, audible: Boolean) {
        val complete = finishPreview ?: return
        finishPreview = null
        stopAllOutputs()
        complete(event, audible)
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
            is SafetyDecision.Block -> {
                observer.onInterventionBlocked(
                    profile = GroundingProfile.SILENT,
                    initiationSource = InitiationSource.AUTOMATIC_OFFER,
                    reason = decision.reason,
                )
                transitionTo(newCooldown(), event)
            }
        }
    }

    private fun handleOfferAccepted(
        event: InterventionEvent,
        startEpoch: Long,
    ) {
        if (_state.value !is InterventionState.Offered) return

        val profile = defaultOfferProfileProvider()
        // Recheck safety before starting playback (architecture spec §9).
        val decision =
            safetyGate.evaluate(
                InterventionRequest(
                    initiation = InitiationSource.NOTIFICATION,
                    profile = profile,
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
                    profile = profile,
                    initiationSource = InitiationSource.AUTOMATIC_OFFER,
                    output = decision.output,
                    event = event,
                    startEpoch = startEpoch,
                    previous = _state.value,
                )

            is SafetyDecision.Block -> {
                _lastBlockReason.value = decision.reason
                observer.onInterventionBlocked(profile, InitiationSource.AUTOMATIC_OFFER, decision.reason)
                transitionTo(newCooldown(), event)
            }
        }
    }

    private fun handleOfferEnded(event: InterventionEvent) {
        if (_state.value !is InterventionState.Offered) return
        transitionTo(newCooldown(), event)
    }

    private fun handleActiveTermination(event: InterventionEvent) {
        if ((_state.value as? InterventionState.Active)?.previewGain != null) {
            endPreview(event, audible = false)
            return
        }
        if (event is InterventionEvent.Stop || event is InterventionEvent.RouteLost) {
            // Always stop outputs defensively, even outside Active.
            stopAllOutputs()
        }
        val active = _state.value as? InterventionState.Active ?: return

        stopAllOutputs()
        val endReason =
            when (event) {
                InterventionEvent.SessionCompleted -> SessionEndReason.COMPLETED
                InterventionEvent.Stop -> SessionEndReason.USER_STOPPED
                InterventionEvent.RouteLost -> SessionEndReason.ROUTE_LOST
                InterventionEvent.Interrupted -> SessionEndReason.INTERRUPTED
                else -> error("Unexpected termination event: $event")
            }
        observer.onSessionEnded(active.sessionId, active.profile, active.initiationSource, endReason)
        transitionTo(
            InterventionState.OutcomeCheck(
                sessionId = active.sessionId,
                profile = active.profile,
                initiationSource = active.initiationSource,
            ),
            event,
        )
    }

    private fun handlePhaseChanged(event: InterventionEvent.PhaseChanged) {
        val current = _state.value as? InterventionState.Active ?: return
        if (current.sessionId != event.sessionId || current.phase == event.phase) return
        transitionTo(current.copy(phase = event.phase), event)
    }

    private fun handleOutcomeSubmitted(event: InterventionEvent.OutcomeSubmitted) {
        val current = _state.value as? InterventionState.OutcomeCheck ?: return
        observer.onOutcomeSubmitted(current.sessionId, event.outcome, event.triggerRelevance)
        transitionTo(newCooldown(), event)
    }

    private fun handleOutcomeSkipped(event: InterventionEvent) {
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
            is InterventionState.OutcomeCheck,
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
        initiationSource: InitiationSource,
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
                initiationSource = initiationSource,
            ),
            event,
        )
        synchronized(outputLock) {
            val active = _state.value as? InterventionState.Active
            if (startEpoch != preemptionEpoch.get() || active?.sessionId != sessionId) return

            // Starting an output can synchronously dispatch Interrupted.
            observer.onSessionStarted(sessionId, profile, initiationSource, output)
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
