package com.example.grounding.feature.home

import android.content.Context
import android.content.SharedPreferences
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
import com.example.grounding.engine.intervention.InterventionState.Idle
import com.example.grounding.engine.intervention.InterventionState.OutcomeCheck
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
    internal constructor(
        private val coordinator: InterventionCoordinator,
        private val routes: AudioRouteSource,
        private val storage: SharedPreferences,
    ) : ViewModel() {
        @Inject
        constructor(
            coordinator: InterventionCoordinator,
            routes: AudioRouteSource,
            @ApplicationContext context: Context,
        ) : this(coordinator, routes, context.coveOptions())

        private val plan = MutableStateFlow(readCovePlan { storage })
        private val feedback = MutableStateFlow<HomeAction.Reflect?>(null)
        private var voiceRevision = 0L
        val uiState =
            combine(plan, coordinator.state, routes.connection, feedback, coordinator.playbackRevisions) {
                    settings, state, output, answer, playback ->
                val revision = playback.takeIf { state == OutcomeCheck }
                HomeUiState(
                    (state as? Active)?.plan ?: settings,
                    state,
                    output.privateRevision,
                    feedback = answer?.takeIf { it.revision == revision }?.choice,
                    outcomeRevision = revision,
                    voiceRevision = voiceRevision,
                    playbackRevision = playback,
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                HomeUiState(plan.value, coordinator.state.value, playbackRevision = coordinator.playbackRevision),
            )

        init {
            // A locked start or a player warning can arrive without a Home action.
            viewModelScope.launch {
                coordinator.state.collect { state ->
                    if (state != OutcomeCheck) feedback.value = null
                    if (state is Active && state.message != null && plan.value.voice) {
                        plan.value = plan.value.copy(voiceConnection = null)
                    }
                }
            }
            viewModelScope.launch {
                routes.connection.collect { output ->
                    val pending = plan.value
                    plan.value = pending.keepVoiceIfConfirmed(pending, output.privateRevision)
                }
            }
        }

        fun onAction(action: HomeAction) {
            val active = coordinator.state.value as? Active
            when (action) {
                HomeAction.Start, HomeAction.Tile, is HomeAction.PlayFrom -> {
                    // An old Start must not resume a new pause or bypass an output warning.
                    if (action is HomeAction.PlayFrom &&
                        (action.revision != coordinator.playbackRevision || action.from !== coordinator.state.value)
                    ) {
                        return
                    }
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
                        val event =
                            if (action == HomeAction.Tile) {
                                InterventionEvent.ResumeFromShortcut(active.sessionId)
                            } else {
                                InterventionEvent.Resume
                            }
                        coordinator.dispatch(event)
                    }
                }
                is HomeAction.CheckInTaps -> {
                    if (active != null || action.revision != coordinator.playbackRevision) return
                    val once = plan.value.copy(duration = 30, mode = SoundMode.TAPS, voiceConnection = null)
                    feedback.value = null
                    coordinator.dispatch(
                        InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP, once),
                    )
                }
                HomeAction.Pause -> coordinator.dispatch(InterventionEvent.Pause)
                HomeAction.Next -> coordinator.dispatch(InterventionEvent.Next)
                HomeAction.Repeat -> coordinator.dispatch(InterventionEvent.Repeat)
                HomeAction.Quiet -> {
                    plan.value = plan.value.copy(voiceConnection = null)
                    coordinator.dispatch(InterventionEvent.Quiet)
                }
                HomeAction.End -> {
                    feedback.value = null
                    coordinator.dispatch(InterventionEvent.Stop)
                }
                is HomeAction.StopExercise -> {
                    val revision = action.exerciseRevision
                    if (active?.exerciseRevision == revision && coordinator.playbackRevision == revision) {
                        coordinator.dispatch(InterventionEvent.Stop)
                        // State observers can synchronously start a replacement during dispatch.
                        if (coordinator.state.value == Idle && coordinator.playbackRevision == revision + 1) {
                            feedback.value = null
                            action.onStopped()
                        }
                    }
                }
                is HomeAction.Reflect ->
                    if (coordinator.state.value == OutcomeCheck &&
                        coordinator.playbackRevision == action.revision &&
                        feedback.value?.revision != action.revision
                    ) {
                        feedback.value = action
                    }
                is HomeAction.ConfirmVoice ->
                    if (active == null &&
                        plan.value.audible &&
                        !plan.value.voice &&
                        action.revision == voiceRevision &&
                        routes.currentConnection().privateRevision == action.connection
                    ) {
                        // A delayed duplicate must not undo a later revocation on the same headphones.
                        voiceRevision++
                        plan.value = plan.value.copy(voiceConnection = action.connection)
                    }
                is HomeAction.Change ->
                    if (active == null) {
                        // The callbacks may run before Compose has rendered the previous edit.
                        val latest = plan.value
                        val connection = routes.connection.value.privateRevision
                        val p = action.update(latest).keepVoiceIfConfirmed(latest, connection)
                        plan.value = p
                        storage
                            .edit()
                            // Only an explicit save may clean up stale fields in an older file.
                            .remove("voice")
                            .remove("voiceConnection")
                            .remove("feedback")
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

/** A delayed settings edit can keep an existing confirmation but cannot turn voice back on. */
internal fun CovePlan.keepVoiceIfConfirmed(
    previous: CovePlan,
    connection: Long?,
): CovePlan =
    if (audible && voiceConnection == previous.voiceConnection && voiceConnection == connection) {
        this
    } else {
        copy(voiceConnection = null)
    }

private fun Context.coveOptions() = getSharedPreferences("cove-options", Context.MODE_PRIVATE)

/** A locked Quick Settings tap has no activity or ViewModel. Use the same defaults and decoding. */
fun savedCovePlan(context: Context): CovePlan = readCovePlan { context.coveOptions() }

// A failed read is different from a first launch with no saved choices.
private inline fun readCovePlan(storage: () -> SharedPreferences): CovePlan {
    val saved =
        try {
            storage().all
        } catch (_: IllegalStateException) {
            return CovePlan(mode = SoundMode.SILENT)
        } catch (_: SecurityException) {
            return CovePlan(mode = SoundMode.SILENT)
        }
    return restorePlan(saved)
}

/** Restore only local options. A previous session cannot grant voice consent. */
internal fun restorePlan(saved: Map<String, *>): CovePlan {
    val defaults = CovePlan()
    if (saved.isEmpty()) return defaults

    // A tile can start playback immediately. Keep an unreadable sound choice or level quiet.
    val mode = SoundMode.entries.firstOrNull { it.name == saved["mode"] } ?: SoundMode.SILENT
    val gain = (saved["gain"] as? Float)?.takeIf { it in CovePlan.gainRange }
    return CovePlan(
        duration = (saved["length"] as? Int)?.takeIf { it in CovePlan.supportedDurations } ?: defaults.duration,
        mode = if (gain == null && mode != SoundMode.TAPS) SoundMode.SILENT else mode,
        anchor = Anchor.entries.firstOrNull { it.name == saved["anchor"] } ?: defaults.anchor,
        gain = gain ?: defaults.gain,
        taps = saved["taps"] as? Boolean ?: defaults.taps,
    )
}
