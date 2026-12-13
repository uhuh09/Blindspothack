package com.example.grounding.app.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.engine.audio.GroundingPlaybackCallbacks
import com.example.grounding.engine.audio.Media3GroundingPlayer
import com.example.grounding.engine.intervention.GroundingProtocol
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.engine.safety.isPrivateHeadphones
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Connects platform events (audio route changes, Media3 callbacks, session phase/cooldown timers,
 * and playback foreground service lifecycle) to the single [InterventionCoordinator].
 */
@Singleton
class SessionRuntimeBridge
    @Inject
    constructor(
        @ApplicationContext private val appContext: Context,
        private val coordinator: InterventionCoordinator,
        private val audioRouteSource: AudioRouteSource,
        private val media3Player: Media3GroundingPlayer,
        private val clock: MonotonicClock,
        private val preferencesCache: PreferencesRuntimeCache,
        private val historyRecorder: SessionHistoryRecorder,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var started = false
        private var sessionTimerJob: Job? = null
        private var cooldownTimerJob: Job? = null
        private var trackedSessionId: String? = null

        fun start() {
            if (started) return
            started = true

            preferencesCache.start(scope)
            historyRecorder.start(scope)
            media3Player.setCallbacks(playbackCallbacks)
            observeAudioRoute()
            observeCoordinatorState()
        }

        private val playbackCallbacks =
            object : GroundingPlaybackCallbacks {
                override fun requestPlaybackService(sessionId: String) {
                    val intent = Intent(appContext, GroundingPlaybackService::class.java)
                    intent.action = GroundingPlaybackService.ACTION_START
                    intent.putExtra(GroundingPlaybackService.EXTRA_SESSION_ID, sessionId)
                    try {
                        ContextCompat.startForegroundService(appContext, intent)
                    } catch (_: IllegalStateException) {
                        coordinator.dispatch(InterventionEvent.Interrupted)
                    } catch (_: SecurityException) {
                        coordinator.dispatch(InterventionEvent.Interrupted)
                    }
                }

                override fun onPlaybackStopped() {
                    if (coordinator.activeOutput.value != AllowedOutput.AUDIO) {
                        appContext.stopService(Intent(appContext, GroundingPlaybackService::class.java))
                    }
                }

                override fun onPlaybackCompleted(sessionId: String) {
                    coordinator.dispatch(InterventionEvent.SessionCompleted)
                }

                override fun onAudioGainPreviewFinished(sessionId: String, audible: Boolean) {
                    coordinator.dispatch(InterventionEvent.AudioGainPreviewFinished(sessionId, audible))
                }

                override fun onPlaybackInterrupted(sessionId: String) {
                    coordinator.dispatch(InterventionEvent.Interrupted)
                }

                override fun onAudioBecomingNoisy(sessionId: String) {
                    coordinator.dispatch(InterventionEvent.RouteLost)
                }
            }

        private fun observeAudioRoute() {
            scope.launch {
                audioRouteSource.route.collect { route ->
                    val activeAudio =
                        coordinator.state.value is InterventionState.Active &&
                            coordinator.activeOutput.value == AllowedOutput.AUDIO
                    if (activeAudio && !route.isPrivateHeadphones) {
                        // Unexpected route change during audio playback: stop immediately (rule #15).
                        coordinator.dispatch(InterventionEvent.RouteLost)
                    } else if (route.isPrivateHeadphones &&
                        coordinator.lastBlockReason.value == BlockReason.UNSAFE_ROUTE
                    ) {
                        coordinator.dispatch(InterventionEvent.ClearBlockReason)
                    }
                }
            }
        }

        private fun observeCoordinatorState() {
            scope.launch {
                coordinator.state.collect { state ->
                    when (state) {
                        is InterventionState.Active -> {
                            cooldownTimerJob?.cancel()
                            cooldownTimerJob = null
                            if (trackedSessionId != state.sessionId) {
                                trackedSessionId = state.sessionId
                                launchSessionTimer(state)
                            }
                        }

                        is InterventionState.Cooldown -> {
                            cancelSessionTimer()
                            launchCooldownTimer(state.untilMs)
                        }

                        else -> {
                            cancelSessionTimer()
                            cooldownTimerJob?.cancel()
                            cooldownTimerJob = null
                        }
                    }
                }
            }
        }

        private fun launchSessionTimer(session: InterventionState.Active) {
            sessionTimerJob?.cancel()
            sessionTimerJob =
                scope.launch {
                    val (sessionId, profile) = session
                    if (session.previewGain != null) {
                        delay(GAIN_PREVIEW_TIMEOUT_MS)
                        coordinator.dispatch(InterventionEvent.AudioGainPreviewFinished(sessionId, audible = false))
                        return@launch
                    }
                    val schedule = GroundingProtocol.phaseSchedule(profile)
                    var elapsedMs = 0L
                    for ((offsetMs, phase) in schedule.drop(1)) {
                        val waitMs = (offsetMs - elapsedMs).coerceAtLeast(0L)
                        if (waitMs > 0L) delay(waitMs)
                        elapsedMs = offsetMs
                        coordinator.dispatch(InterventionEvent.PhaseChanged(sessionId, phase))
                    }

                    val totalDurationMs = GroundingProtocol.durationMs(profile) ?: return@launch
                    val remainingMs = (totalDurationMs - elapsedMs).coerceAtLeast(0L)
                    if (remainingMs > 0L) delay(remainingMs)
                    coordinator.dispatch(InterventionEvent.SessionCompleted)
                }
        }

        private fun cancelSessionTimer() {
            trackedSessionId = null
            sessionTimerJob?.cancel()
            sessionTimerJob = null
        }

        private fun launchCooldownTimer(untilMs: Long) {
            cooldownTimerJob?.cancel()
            cooldownTimerJob =
                scope.launch {
                    val remainingMs = (untilMs - clock.nowMs()).coerceAtLeast(0L)
                    if (remainingMs > 0L) delay(remainingMs)
                    coordinator.dispatch(InterventionEvent.CooldownElapsed)
                }
        }

        private companion object {
            const val GAIN_PREVIEW_TIMEOUT_MS = 10_000L
        }
    }
