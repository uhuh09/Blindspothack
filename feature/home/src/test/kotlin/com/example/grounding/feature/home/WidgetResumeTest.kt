package com.example.grounding.feature.home

import android.content.SharedPreferences
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.Anchor
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.DefaultInterventionCoordinator
import com.example.grounding.engine.intervention.GroundingPlayer
import com.example.grounding.engine.intervention.HapticPlayer
import com.example.grounding.engine.intervention.InterventionEvent
import com.example.grounding.engine.intervention.InterventionState
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioConnection
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.DefaultSafetyGate
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy

private const val PAUSED_AT_MS = 7_050L

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetResumeTest {
    private val tracker = AudioConnectionTracker()
    private var onRouteRead: (() -> Unit)? = null
    private val routes =
        object : AudioRouteSource {
            override val connection = tracker.connection

            override fun currentConnection(): AudioConnection {
                val read = onRouteRead
                onRouteRead = null
                read?.invoke()
                return connection.value
            }
        }
    private var timeMs = 0L
    private val clock = MonotonicClock { timeMs }
    private val routeGate = DefaultSafetyGate(routes, clock)
    private var allowWithoutVerification = false
    private val safetyGate =
        object : SafetyGate {
            override fun evaluate(request: InterventionRequest): SafetyDecision =
                if (allowWithoutVerification) SafetyDecision.Allow(AllowedOutput.AUDIO) else routeGate.evaluate(request)
        }
    private val player =
        object : GroundingPlayer {
            override var positionMs = 0L
            override var playing = false
            val starts = mutableListOf<Pair<CovePlan, Long>>()

            override fun start(
                plan: CovePlan,
                fromMs: Long,
                expectedOutput: AudioConnection,
                interrupted: () -> Unit,
            ) {
                starts.add(plan to fromMs)
                positionMs = fromMs
                playing = true
            }

            override fun say(prompt: Int) = error("Voice was never enabled")

            override fun stop() {
                playing = false
            }
        }
    private var taps = 0
    private val haptics =
        object : HapticPlayer {
            override fun tap() {
                taps++
            }

            override fun stop() = Unit
        }
    private val engine = DefaultInterventionCoordinator(safetyGate, player, haptics, clock)
    private val active get() = engine.state.value as Active

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun unchangedHeadphonesResumeAtTheSamePositionOnceAfterRecreation() {
        pauseOnHeadphones()
        tapWidgetTwice()
        assertEquals(listOf(0L, PAUSED_AT_MS), player.starts.map { it.second })
        assertTrue(player.playing)
        assertNull(active.message)
    }

    @Test
    fun unplugAfterApprovalBeforeWidgetPlayerStart() = changeAfterApproval(AudioRoute.BUILT_IN_SPEAKER)

    @Test
    fun sameTypeSwapAfterApprovalBeforeWidgetPlayerStart() = changeAfterApproval(AudioRoute.WIRED_HEADPHONES)

    private fun changeAfterApproval(route: AudioRoute) {
        val paused = pauseOnHeadphones()
        val swap =
            CoroutineScope(Dispatchers.Unconfined).launch {
                engine.state.first { it is Active && !it.paused }
                check(player.starts.size == 1)
                tracker.update(route, setOf(3))
            }

        tapWidgetTwice()

        assertTrue(swap.isCompleted && !swap.isCancelled)
        assertStillPausedForReview(paused)
    }

    @Test
    fun unplugDuringAnOrdinaryPauseCannotResumeThroughTheSpeaker() {
        val paused = pauseOnHeadphones()
        tracker.update(AudioRoute.BUILT_IN_SPEAKER, setOf(3))

        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun sameTypeReplacementCannotResumeAfterRecreation() {
        val paused = pauseOnHeadphones()
        tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(2))

        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun unknownOutputCannotReplaceThePausedSession() {
        val paused = pauseOnHeadphones()
        tracker.update(AudioRoute.SHARED_OR_UNKNOWN)

        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun anAllowWithoutAnOutputCannotStartAudioOrBeReusedByTheWidget() {
        allowWithoutVerification = true
        withHome { onAction(HomeAction.Start) }
        assertTrue(active.paused)
        assertNotNull(active.message)
        allowWithoutVerification = false
        tapWidgetTwice()
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun widgetRequiresVerifiedOutputWhenResuming() {
        val paused = pauseOnHeadphones()
        allowWithoutVerification = true

        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun widgetCannotClearAReviewWarningEvenWithUnchangedHeadphones() {
        pauseOnHeadphones()
        engine.dispatch(InterventionEvent.Interrupted)
        val warned = active
        assertNotNull(warned.message)

        tapWidgetTwice()

        assertEquals(warned, active)
        assertStillPausedForReview(warned)

        engine.dispatch(InterventionEvent.Pause)
        tapWidgetTwice()
        assertEquals(warned, active)
        assertStillPausedForReview(warned)
    }

    @Test
    fun theFreshRouteReadCanRejectAChangeTheWidgetHasNotSeen() {
        val paused = pauseOnHeadphones()
        onRouteRead = { tracker.update(AudioRoute.BUILT_IN_SPEAKER, setOf(3)) }

        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun aDelayedResumeCannotActOnADifferentPausedSession() {
        val queued = InterventionEvent.ResumeFromShortcut(pauseOnHeadphones().sessionId)
        engine.dispatch(InterventionEvent.Stop)
        val replacement = pauseOnHeadphones()

        engine.dispatch(queued)

        assertEquals(replacement, active)
        assertEquals(listOf(0L, 0L), player.starts.map { it.second })
        assertFalse(player.playing)
    }

    @Test
    fun afterStopAFreshManualSpeakerStartStillPlaysWithoutVoice() {
        pauseOnHeadphones()
        tracker.update(AudioRoute.BUILT_IN_SPEAKER, setOf(3))
        withHome {
            onAction(HomeAction.End)
            onAction(HomeAction.Start)
        }

        assertEquals(listOf(0L, 0L), player.starts.map { it.second })
        assertFalse(player.starts.last().first.voice)
        assertTrue(player.playing)
    }

    @Test
    fun stopDuringTheFinalResumeCheckWins() {
        pauseOnHeadphones()
        onRouteRead = { onRouteRead = { engine.dispatch(InterventionEvent.Stop) } }
        withHome { onAction(HomeAction.Tile) }

        assertEquals(InterventionState.Idle, engine.state.value)
        assertEquals(listOf(0L), player.starts.map { it.second })
        assertFalse(player.playing)
    }

    @Test
    fun interruptionDuringTheFinalCheckBlocksEvenARepeatedShortcut() {
        val paused = pauseOnHeadphones()
        onRouteRead = { onRouteRead = { engine.dispatch(InterventionEvent.Interrupted) } }
        tapWidgetTwice()

        assertStillPausedForReview(paused)
    }

    @Test
    fun stopDuringTheResumeRouteReadWins() {
        pauseOnHeadphones()
        onRouteRead = { engine.dispatch(InterventionEvent.Stop) }
        withHome { onAction(HomeAction.Tile) }

        engine.dispatch(InterventionEvent.Tick)
        assertEquals(InterventionState.Idle, engine.state.value)
        assertEquals(listOf(0L), player.starts.map { it.second })
        assertFalse(player.playing)
        assertEquals(0, taps)
    }

    @Test
    fun silentCanResumeWithoutAudioOrTapsAfterOutputChanges() {
        tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        withHome(SoundMode.SILENT) {
            onAction(HomeAction.Start)
            timeMs = PAUSED_AT_MS
            engine.dispatch(InterventionEvent.Tick)
            onAction(HomeAction.Pause)
        }
        tracker.update(AudioRoute.SHARED_OR_UNKNOWN)

        tapWidgetTwice()
        assertFalse(active.paused)
        assertEquals(SoundMode.SILENT, active.plan.mode)
        assertEquals(PAUSED_AT_MS, active.positionMs)
        timeMs = 8_460L
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(8_460L, active.positionMs)
        assertTrue(player.starts.isEmpty())
        assertEquals(0, taps)
    }

    @Test
    fun inaccessibleOptionsDoNotEnableSoundOrTaps() {
        for (failure in listOf(IllegalStateException(), SecurityException())) {
            withHome(readFailure = failure) {
                onAction(HomeAction.Tile)
                assertEquals(SoundMode.SILENT, active.plan.mode)
                assertFalse(active.plan.voice)
                assertFalse(active.plan.vibrates)
                assertTrue(player.starts.isEmpty())
                onAction(HomeAction.End)
            }
        }
    }

    @Test
    fun feedbackDoesNotCarryIntoASessionStartedOutsideHome() {
        tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        withHome {
            onAction(HomeAction.Start)
            engine.dispatch(InterventionEvent.SessionCompleted)
            val answer = HomeAction.Reflect("Helpful", checkNotNull(uiState.value.outcomeRevision))
            onAction(answer)
            onAction(answer.copy(choice = "Uncomfortable"))
            assertEquals("Helpful", uiState.value.feedback)
            engine.dispatch(
                InterventionEvent.ManualStart(GroundingProfile.VOICE_FREE, InitiationSource.QUICK_SETTINGS_TILE),
            )
            assertTrue(player.playing)
            engine.dispatch(InterventionEvent.SessionCompleted)
            assertTrue(uiState.value.done)
            onAction(answer)
            assertNull(uiState.value.feedback)
            onAction(HomeAction.Reflect("No change", checkNotNull(uiState.value.outcomeRevision)))
            assertEquals("No change", uiState.value.feedback)
        }
    }

    @Test
    fun lateFeedbackCannotFollowStop() {
        withHome(SoundMode.SILENT) {
            onAction(HomeAction.Start)
            engine.dispatch(InterventionEvent.SessionCompleted)
            val answer = HomeAction.Reflect("Helpful", checkNotNull(uiState.value.outcomeRevision))
            onAction(HomeAction.End)
            onAction(answer)
            assertNull(uiState.value.feedback)
        }
    }

    @Test
    fun rapidSettingsEditsSurviveRecreatingHomeAndStarting() {
        val headphones = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val saved = mutableMapOf<String, Any>()
        val expected = CovePlan(180, SoundMode.CENTERED, Anchor.FEET, taps = true, gain = 0.24f)
        withHome(writable = saved) {
            onAction(HomeAction.ConfirmVoice(headphones.revision, uiState.value.voiceRevision))
            val changeVolume = { onAction(HomeAction.Change { it.copy(gain = 0.24f) }) }
            val chooseFeet = { onAction(HomeAction.Change { it.copy(anchor = Anchor.FEET) }) }
            changeVolume()
            chooseFeet()
            assertEquals(0.24f, uiState.value.plan.gain, 0f)
            assertEquals(Anchor.FEET, uiState.value.plan.anchor)
            onAction(HomeAction.Change { it.copy(duration = 180) })
            onAction(HomeAction.Change { it.copy(mode = SoundMode.CENTERED) })
            onAction(HomeAction.Change { it.copy(taps = true) })
            assertEquals(expected.copy(voiceConnection = headphones.revision), uiState.value.plan)
            assertEquals(setOf("length", "mode", "anchor", "gain", "taps"), saved.keys)
            assertTrue(player.starts.isEmpty())
        }
        withHome(writable = saved) {
            assertEquals(expected, uiState.value.plan)
            assertNull(uiState.value.feedback)
            onAction(uiState.value.playAction())
            assertEquals(expected to 0L, player.starts.single())
        }
    }

    @Test
    fun explicitSaveDropsOldPrivateFieldsAndKeepsOtherKeys() {
        val connection = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val saved =
            mutableMapOf<String, Any>(
                "mode" to "CENTERED",
                "gain" to 0.2f,
                "voice" to true,
                "voiceConnection" to connection.revision,
                "feedback" to "Helpful",
                "other" to 7,
            )
        val before = saved.toMap()
        withHome(writable = saved) {
            assertFalse(uiState.value.plan.voice)
            assertNull(uiState.value.feedback)
            val confirm = HomeAction.ConfirmVoice(connection.revision, uiState.value.voiceRevision)
            onAction(confirm)
            assertTrue(uiState.value.plan.voice)
            assertEquals(before, saved)
            onAction(HomeAction.Change { it.copy(duration = 30, voiceConnection = null) })
            onAction(confirm)
            assertFalse(uiState.value.plan.voice)
            assertEquals(7, saved["other"])
            assertEquals(setOf("length", "mode", "anchor", "taps", "gain", "other"), saved.keys)
            assertEquals(CovePlan(30, SoundMode.CENTERED, gain = 0.2f), restorePlan(saved))
        }
    }

    @Test
    fun lateConfirmationCannotUndoSilenceOnTheSameHeadphones() {
        val original = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        withHome {
            val confirm = HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision)
            onAction(confirm)
            onAction(HomeAction.Start)
            assertTrue(active.plan.voice)
            onAction(HomeAction.Quiet)
            assertFalse(active.plan.voice)
            onAction(HomeAction.End)
            onAction(confirm)
            onAction(HomeAction.Start)
            assertFalse(active.plan.voice)
        }
    }

    @Test
    fun revokedGuideCannotReturnOnNextStartThroughHome() {
        val original = tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        withHome {
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            onAction(HomeAction.Start)
            assertTrue(active.plan.voice)
            onAction(HomeAction.Pause)
            onAction(HomeAction.Start)
            assertTrue(active.plan.voice)
            engine.dispatch(InterventionEvent.RouteLost)
            assertFalse(active.plan.voice)
            onAction(HomeAction.End)
            onAction(HomeAction.Start)
            assertFalse(active.plan.voice)
            onAction(HomeAction.End)
            onAction(HomeAction.ConfirmVoice(original.revision, uiState.value.voiceRevision))
            onAction(HomeAction.Start)
            assertTrue(active.plan.voice)
        }
    }

    @Test
    fun checkInStartsOnlyOneQuietExerciseAndPreservesTheSavedPlan() {
        withHome {
            val before = uiState.value.plan
            val press = HomeAction.CheckInTaps(engine.playbackRevision)
            onAction(press)
            assertEquals(SoundMode.TAPS, active.plan.mode)
            assertEquals(30, active.plan.duration)
            assertFalse(active.plan.voice)
            assertTrue(player.starts.isEmpty())
            onAction(HomeAction.End)
            onAction(press)
            assertEquals(InterventionState.Idle, engine.state.value)
            assertEquals(before, uiState.value.plan)
        }
    }

    private fun pauseOnHeadphones(): Active {
        tracker.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        withHome {
            onAction(HomeAction.Start)
            player.positionMs = PAUSED_AT_MS
            engine.dispatch(InterventionEvent.Tick)
            onAction(HomeAction.Pause)
        }
        return active.also {
            assertTrue(it.paused)
            assertEquals(PAUSED_AT_MS, it.positionMs)
            assertNull(it.message)
        }
    }

    private fun tapWidgetTwice() =
        withHome {
            onAction(HomeAction.Tile)
            onAction(HomeAction.Tile)
        }

    private fun assertStillPausedForReview(paused: Active) {
        assertEquals(listOf(0L), player.starts.map { it.second })
        assertFalse(player.playing)
        assertEquals(paused.sessionId, active.sessionId)
        assertEquals(PAUSED_AT_MS, active.positionMs)
        assertTrue(active.paused)
        assertNotNull(active.message)
    }

    private fun editor(saved: MutableMap<String, Any>): SharedPreferences.Editor {
        val type = SharedPreferences.Editor::class.java
        val pending = saved.toMutableMap()
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "putString", "putFloat", "putInt", "putBoolean" -> pending[args[0] as String] = args[1]
                "remove" -> pending.remove(args[0] as String)
                "apply" -> {
                    saved.clear()
                    saved.putAll(pending)
                }
                else -> error("Unexpected editor call")
            }
            proxy
        } as SharedPreferences.Editor
    }

    private fun withHome(
        mode: SoundMode = SoundMode.SPATIAL,
        readFailure: RuntimeException? = null,
        writable: MutableMap<String, Any>? = null,
        use: HomeViewModel.() -> Unit,
    ) {
        val options = mapOf("mode" to mode.name, "gain" to 0.38f, "taps" to true)
        val type = SharedPreferences::class.java
        val storage =
            Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
                when (method.name) {
                    "getAll" -> {
                        if (readFailure != null) throw readFailure
                        writable?.toMap() ?: options
                    }
                    "edit" -> editor(checkNotNull(writable))
                    else -> error("Unexpected preferences call")
                }
            } as SharedPreferences
        val home = HomeViewModel(engine, routes, storage)
        try {
            home.use()
        } finally {
            home.viewModelScope.cancel()
        }
    }
}
