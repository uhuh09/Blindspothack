package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason

/**
 * Serialized lifecycle hooks emitted by [DefaultInterventionCoordinator] in exact causal order.
 * Implementations must remain fast and non-blocking (e.g. enqueue onto a coroutine channel).
 */
interface InterventionObserver {
    fun onSessionStarted(
        sessionId: String,
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        output: AllowedOutput,
    ) {}

    fun onSessionEnded(
        sessionId: String,
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        endReason: SessionEndReason,
    ) {}

    fun onOutcomeSubmitted(
        sessionId: String,
        outcome: SessionOutcome,
        triggerRelevance: TriggerRelevance,
    ) {}

    fun onInterventionBlocked(
        profile: GroundingProfile,
        initiationSource: InitiationSource,
        reason: BlockReason,
    ) {}

    data object NoOp : InterventionObserver
}
