package com.example.grounding.feature.home

import com.example.grounding.core.model.CovePlan
import com.example.grounding.engine.intervention.InterventionState

data class HomeUiState(
    val plan: CovePlan = CovePlan(),
    val session: InterventionState = InterventionState.Idle,
    val privateOutput: Boolean = false,
    val feedback: String? = null,
) {
    val active get() = session as? InterventionState.Active
    val done get() = session == InterventionState.OutcomeCheck
}

sealed interface HomeAction {
    data object Start : HomeAction

    data object Tile : HomeAction

    data object Pause : HomeAction

    data object Next : HomeAction

    data object Repeat : HomeAction

    data object Quiet : HomeAction

    data object End : HomeAction

    data class Change(
        val plan: CovePlan,
    ) : HomeAction

    data class Reflect(
        val choice: String,
    ) : HomeAction
}
