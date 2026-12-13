package com.example.grounding.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Reference pattern: the ViewModel maps engine state to UI state and forwards user
 * actions as events. It never owns session state; the coordinator does.
 */
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
    ) : ViewModel() {
        val uiState: StateFlow<HomeUiState> =
            coordinator.state
                .map { HomeUiState(sessionActive = it is InterventionState.Active) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

        fun onAction(action: HomeAction) {
            when (action) {
                HomeAction.GroundMeClicked ->
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP),
                    )
            }
        }
    }
