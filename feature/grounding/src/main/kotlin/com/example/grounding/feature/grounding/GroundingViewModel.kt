package com.example.grounding.feature.grounding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Observes coordinator session state and dispatches user actions.
 * Feedback answers flow through [InterventionEvent.OutcomeSubmitted] and are encrypted
 * before persistence by the session history recorder (ADR 0006).
 */
@HiltViewModel
class GroundingViewModel
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
    ) : ViewModel() {
        private val selectedRelevanceForSession = MutableStateFlow<Pair<String, TriggerRelevance>?>(null)

        val uiState: StateFlow<GroundingUiState> =
            combine(
                coordinator.state,
                coordinator.activeOutput,
                selectedRelevanceForSession,
            ) { state, output, relevancePair ->
                val mode =
                    when (state) {
                        is InterventionState.Active ->
                            GroundingScreenMode.Active(
                                profile = state.profile,
                                phase = state.phase,
                                output = output,
                            )

                        is InterventionState.OutcomeCheck -> {
                            val selectedRelevance =
                                if (relevancePair?.first == state.sessionId) {
                                    relevancePair.second
                                } else {
                                    TriggerRelevance.UNKNOWN
                                }
                            GroundingScreenMode.OutcomeCheck(
                                profile = state.profile,
                                askTriggerRelevance = state.initiationSource == InitiationSource.AUTOMATIC_OFFER,
                                selectedTriggerRelevance = selectedRelevance,
                            )
                        }

                        else -> GroundingScreenMode.Inactive
                    }
                GroundingUiState(mode = mode)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GroundingUiState())

        fun onAction(action: GroundingAction) {
            when (action) {
                GroundingAction.EndSessionClicked ->
                    coordinator.dispatch(InterventionEvent.Stop)

                is GroundingAction.TriggerRelevanceSelected -> {
                    val outcomeState = coordinator.state.value as? InterventionState.OutcomeCheck ?: return
                    val current = selectedRelevanceForSession.value
                    val next =
                        if (current?.first == outcomeState.sessionId && current.second == action.relevance) {
                            TriggerRelevance.UNKNOWN
                        } else {
                            action.relevance
                        }
                    selectedRelevanceForSession.value = outcomeState.sessionId to next
                }

                is GroundingAction.OutcomeSelected -> {
                    if (action.outcome == SessionOutcome.SKIPPED) {
                        selectedRelevanceForSession.value = null
                        coordinator.dispatch(InterventionEvent.OutcomeSkipped)
                    } else {
                        val outcomeState = coordinator.state.value as? InterventionState.OutcomeCheck
                        val relevance =
                            if (outcomeState != null &&
                                selectedRelevanceForSession.value?.first == outcomeState.sessionId
                            ) {
                                selectedRelevanceForSession.value?.second ?: TriggerRelevance.UNKNOWN
                            } else {
                                TriggerRelevance.UNKNOWN
                            }
                        selectedRelevanceForSession.value = null
                        coordinator.dispatch(
                            InterventionEvent.OutcomeSubmitted(
                                outcome = action.outcome,
                                triggerRelevance = relevance,
                            ),
                        )
                    }
                }

                GroundingAction.SkipOutcomeClicked -> {
                    selectedRelevanceForSession.value = null
                    coordinator.dispatch(InterventionEvent.OutcomeSkipped)
                }
            }
        }
    }
