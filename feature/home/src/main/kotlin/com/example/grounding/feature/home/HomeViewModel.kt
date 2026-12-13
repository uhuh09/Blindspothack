package com.example.grounding.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.preferences.UserPreferencesRepository
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AudioRouteSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Reference pattern: the ViewModel maps engine state and preferences to UI state and forwards
 * user actions as events. It never owns session state; the coordinator does.
 */
@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
        audioRouteSource: AudioRouteSource,
        private val preferencesRepository: UserPreferencesRepository,
    ) : ViewModel() {
        val uiState: StateFlow<HomeUiState> =
            combine(
                coordinator.state,
                audioRouteSource.route,
                coordinator.lastBlockReason,
                preferencesRepository.preferences,
            ) { state, route, blockedReason, prefs ->
                HomeUiState(
                    sessionActive = state is InterventionState.Active,
                    audioRoute = route,
                    monitoringArmed = state is InterventionState.Monitoring,
                    blockedReason = blockedReason,
                    selectedProfile = prefs.defaultProfile,
                    silentFallbackEnabled = prefs.silentFallbackEnabled,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

        fun onAction(action: HomeAction) {
            when (action) {
                HomeAction.GroundMeClicked ->
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(
                            profile = uiState.value.selectedProfile,
                            source = InitiationSource.APP,
                        ),
                    )

                HomeAction.SilentGroundingClicked ->
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP),
                    )

                is HomeAction.ProfileSelected -> {
                    viewModelScope.launch {
                        preferencesRepository.setDefaultProfile(action.profile)
                    }
                }

                HomeAction.DismissNoticeClicked ->
                    coordinator.dispatch(InterventionEvent.ClearBlockReason)

                HomeAction.OpenSupportClicked -> Unit
            }
        }
    }
