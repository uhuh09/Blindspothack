package com.example.grounding.feature.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        private val coordinator: InterventionCoordinator,
        private val routes: AudioRouteSource,
        @ApplicationContext context: Context,
    ) : ViewModel() {
        private val storage = context.getSharedPreferences("cove-options", Context.MODE_PRIVATE)
        private val plan =
            MutableStateFlow(
                CovePlan(
                    duration = storage.getInt("length", 90),
                    mode = SoundMode.valueOf(storage.getString("mode", "SPATIAL")!!),
                    anchor = Anchor.valueOf(storage.getString("anchor", "HANDS")!!),
                    gain = storage.getFloat("gain", 0.38f),
                    taps = storage.getBoolean("taps", false),
                ),
            )
        private val feedback = MutableStateFlow<String?>(null)
        val uiState =
            combine(plan, coordinator.state, routes.route, feedback) { settings, state, route, answer ->
                HomeUiState((state as? Active)?.plan ?: settings, state, route == AudioRoute.WIRED_HEADPHONES, answer)
            }.stateIn(viewModelScope, SharingStarted.Eagerly, HomeUiState(plan.value, coordinator.state.value))

        init {
            viewModelScope.launch {
                routes.route.collect {
                    if (it != AudioRoute.WIRED_HEADPHONES &&
                        plan.value.voice
                    ) {
                        plan.value = plan.value.copy(voice = false)
                    }
                }
            }
        }

        fun onAction(action: HomeAction) {
            val active = coordinator.state.value as? Active
            when (action) {
                HomeAction.Start, HomeAction.Tile -> {
                    feedback.value = null
                    val source =
                        if (action ==
                            HomeAction.Tile
                        ) {
                            InitiationSource.QUICK_SETTINGS_TILE
                        } else {
                            InitiationSource.APP
                        }
                    if (active == null) {
                        coordinator.dispatch(
                            InterventionEvent.ManualStart(GroundingProfile.STANDARD, source, plan.value),
                        )
                    } else if (active.paused) {
                        coordinator.dispatch(InterventionEvent.Resume)
                    }
                }
                HomeAction.Pause -> coordinator.dispatch(InterventionEvent.Pause)
                HomeAction.Next -> coordinator.dispatch(InterventionEvent.Next)
                HomeAction.Repeat -> coordinator.dispatch(InterventionEvent.Repeat)
                HomeAction.Quiet -> {
                    plan.value = plan.value.copy(voice = false)
                    coordinator.dispatch(InterventionEvent.Quiet)
                }
                HomeAction.End -> {
                    feedback.value = null
                    coordinator.dispatch(InterventionEvent.Stop)
                }
                is HomeAction.Reflect -> feedback.value = action.choice
                is HomeAction.Change ->
                    if (active == null) {
                        val p =
                            action.plan.copy(
                                voice =
                                    action.plan.voice &&
                                        action.plan.audible &&
                                        routes.route.value == AudioRoute.WIRED_HEADPHONES,
                            )
                        plan.value = p
                        storage
                            .edit()
                            .putInt("length", p.duration)
                            .putString("mode", p.mode.name)
                            .putString("anchor", p.anchor.name)
                            .putBoolean("taps", p.taps)
                            .putFloat("gain", p.gain)
                            .apply()
                    }
            }
        }
    }
