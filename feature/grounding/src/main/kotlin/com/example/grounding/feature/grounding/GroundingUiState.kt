package com.example.grounding.feature.grounding

import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.safety.AllowedOutput

/** Everything the active Grounding session screen renders. Immutable; produced by [GroundingViewModel]. */
data class GroundingUiState(
    val mode: GroundingScreenMode = GroundingScreenMode.Inactive,
)

sealed interface GroundingScreenMode {
    data object Inactive : GroundingScreenMode

    data class Active(
        val profile: GroundingProfile,
        val phase: GroundingPhase,
        val output: AllowedOutput?,
    ) : GroundingScreenMode

    data class OutcomeCheck(
        val profile: GroundingProfile,
        val askTriggerRelevance: Boolean = false,
        val selectedTriggerRelevance: TriggerRelevance = TriggerRelevance.UNKNOWN,
    ) : GroundingScreenMode
}

/** Everything the user can do on the Grounding session screen. */
sealed interface GroundingAction {
    data object EndSessionClicked : GroundingAction

    data class TriggerRelevanceSelected(val relevance: TriggerRelevance) : GroundingAction

    data class OutcomeSelected(val outcome: SessionOutcome) : GroundingAction

    data object SkipOutcomeClicked : GroundingAction
}
