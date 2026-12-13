package com.example.grounding.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AudioRouteSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
        audioRouteSource: AudioRouteSource,
    ) : ViewModel() {
        val uiState: StateFlow<HomeUiState> =
            combine(
                coordinator.state,
                audioRouteSource.route,
                coordinator.lastBlockReason,
            ) { state, route, blockedReason ->
                HomeUiState(
                    sessionActive = state is InterventionState.Active,
                    audioRoute = route,
                    monitoringArmed = state is InterventionState.Monitoring,
                    blockedReason = blockedReason,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

        fun onAction(action: HomeAction) {
            when (action) {
                HomeAction.GroundMeClicked ->
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP),
                    )

                HomeAction.SilentGroundingClicked ->
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP),
                    )

                HomeAction.DismissNoticeClicked ->
                    coordinator.dispatch(InterventionEvent.ClearBlockReason)

                HomeAction.OpenSupportClicked -> Unit
            }
        }
    }
