package com.example.grounding.feature.grounding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Observes coordinator session state and dispatches user actions.
 * Sensitive feedback answers are not persisted until encrypted storage is settled
 * in Phase 2 (docs/safety-and-privacy.md #22).
 */
@HiltViewModel
class GroundingViewModel
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
    ) : ViewModel() {
        val uiState: StateFlow<GroundingUiState> =
            combine(
                coordinator.state,
                coordinator.activeOutput,
            ) { state, output ->
                val mode =
                    when (state) {
                        is InterventionState.Active ->
                            GroundingScreenMode.Active(
                                profile = state.profile,
                                phase = state.phase,
                                output = output,
                            )

                        InterventionState.OutcomeCheck -> GroundingScreenMode.OutcomeCheck
                        else -> GroundingScreenMode.Inactive
                    }
                GroundingUiState(mode = mode)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroundingUiState())

        fun onAction(action: GroundingAction) {
            when (action) {
                GroundingAction.EndSessionClicked ->
                    coordinator.dispatch(InterventionEvent.Stop)

                is GroundingAction.OutcomeSelected -> {
                    val event =
                        if (action.outcome == SessionOutcome.SKIPPED) {
                            InterventionEvent.OutcomeSkipped
                        } else {
                            InterventionEvent.OutcomeSubmitted
                        }
                    coordinator.dispatch(event)
                }

                GroundingAction.SkipOutcomeClicked ->
                    coordinator.dispatch(InterventionEvent.OutcomeSkipped)
            }
        }
    }
