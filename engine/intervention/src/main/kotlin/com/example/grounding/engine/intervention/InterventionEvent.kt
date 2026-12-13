package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerCandidate
import com.example.grounding.core.model.TriggerRelevance

/**
 * Everything that can move the state machine. Events are serialized through the
 * coordinator; [Stop] and [RouteLost] take precedence over playback commands.
 */
sealed interface InterventionEvent {
    data class ManualStart(val profile: GroundingProfile, val source: InitiationSource) : InterventionEvent

    data class PreviewAudioGain(
        val gain: Float,
        val profile: GroundingProfile,
        val onFinished: (audible: Boolean) -> Unit,
    ) : InterventionEvent

    data class AudioGainPreviewFinished(val sessionId: String, val audible: Boolean) : InterventionEvent

    data class CandidateDetected(val candidate: TriggerCandidate) : InterventionEvent

    data object OfferAccepted : InterventionEvent

    data object OfferDismissed : InterventionEvent

    data object OfferExpired : InterventionEvent

    data object Stop : InterventionEvent

    data object RouteLost : InterventionEvent

    data object Interrupted : InterventionEvent

    data object SessionCompleted : InterventionEvent

    data class PhaseChanged(val sessionId: String, val phase: GroundingPhase) : InterventionEvent

    data class OutcomeSubmitted(
        val outcome: SessionOutcome,
        val triggerRelevance: TriggerRelevance = TriggerRelevance.UNKNOWN,
    ) : InterventionEvent

    data object OutcomeSkipped : InterventionEvent

    data object MonitoringEnabled : InterventionEvent

    data object MonitoringDisabled : InterventionEvent

    data object CooldownElapsed : InterventionEvent

    data object ClearBlockReason : InterventionEvent
}
