package com.example.grounding.engine.intervention

import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.TriggerCandidate

/** States of the intervention state machine (architecture spec §9). */
sealed interface InterventionState {
    data object Idle : InterventionState

    data object Monitoring : InterventionState

    data object Evaluating : InterventionState

    data class Offered(val candidate: TriggerCandidate) : InterventionState

    data class Active(
        val sessionId: String,
        val profile: GroundingProfile,
        val phase: GroundingPhase,
        val initiationSource: InitiationSource = InitiationSource.APP,
        val previewGain: Float? = null,
    ) : InterventionState

    data class OutcomeCheck(
        val sessionId: String,
        val profile: GroundingProfile,
        val initiationSource: InitiationSource = InitiationSource.APP,
    ) : InterventionState

    /** Applies to automatic offers only; manual start is always allowed. */
    data class Cooldown(val untilMs: Long) : InterventionState
}
