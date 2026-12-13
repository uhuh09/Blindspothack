package com.example.grounding.feature.home

import android.content.SharedPreferences
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.common.MonotonicClock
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
import com.example.grounding.engine.safety.AudioConnection
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.DefaultSafetyGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundStopTest {
    @Test
    fun oldHomeStopPreservesCompletedOutcomeAndFeedback() = exercise { preservesOutcome(primary()) }

    @Test
    fun oldMenuStopPreservesCompletedOutcomeAndFeedback() = exercise { preservesOutcome(panelStop()) }

    @Test
    fun oldSettingsStopPreservesCompletedOutcomeAndFeedback() = exercise { preservesOutcome(panelStop()) }

    @Test
    fun oldHomeStopLeavesReplacementPlaying() = exercise { preservesReplacement(primary()) }

    @Test
    fun oldMenuStopLeavesReplacementPlayingAndMenuOpen() = exercise { preservesReplacement(panelStop()) }

    @Test
    fun oldSettingsStopLeavesReplacementPlayingAndSettingsOpen() = exercise { preservesReplacement(panelStop()) }

    @Test
    fun callbackBuiltFromAnOlderUiStateStillBelongsToThatExercise() =
        exercise {
            val rendered = home.uiState.value
            engine.dispatch(InterventionEvent.SessionCompleted)
            primary()()
            val replacement = active

            rendered.primaryClick(home::onAction) { opens++ }()

            assertEquals(replacement, engine.state.value)
            assertTrue(player.playing)
        }

    @Test
    fun menuStopDoesNotDismissIfAnImmediateObserverStartsAReplacement() =
        exercise {
            val stop = panelStop()
            val replacement =
                home.viewModelScope.launch(Dispatchers.Unconfined) {
                    engine.state.first { it == InterventionState.Idle }
                    engine.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
                }
            stop()

            assertTrue(replacement.isCompleted)
            assertTrue(player.playing)
            assertEquals(0, closes)
        }

    @Test
    fun homeStopSurvivesPauseAndResumeAtSavedPosition() =
        exercise {
            val stop = primary()
            val firstAttempt = active.sessionId
            player.positionMs = 7050
            engine.dispatch(InterventionEvent.Tick)
            home.onAction(HomeAction.Pause)
            val resume = primary()
            resume()
            resume()
            assertNotEquals(firstAttempt, active.sessionId)
            assertEquals(listOf(0L, 7050L), player.starts)
            stop()
            assertStopped()
            stop()
            assertEquals(listOf(0L, 7050L), player.starts)
        }

    @Test
    fun oldHomeStopEndsInterruptedExerciseWithoutOpeningReview() =
        exercise {
            val stop = primary()
            engine.dispatch(InterventionEvent.Interrupted)
            assertNotNull(active.message)
            stop()
            assertStopped()
            assertEquals(0, opens)
            assertEquals(listOf(0L), player.starts)
        }

    @Test
    fun menuStopEndsPausedExerciseWithoutResuming() =
        exercise {
            val stop = panelStop()
            home.onAction(HomeAction.Pause)
            stop()
            assertStopped()
            assertEquals(1, closes)
        }

    @Test
    fun settingsStopEndsOutputReviewAfterHeadphonesChangeOnlyOnce() =
        exercise {
            home.onAction(HomeAction.Pause)
            val stop = panelStop()
            routes.update(AudioRoute.WIRED_HEADPHONES, setOf(2))
            primary()()
            assertTrue(active.paused)
            assertNotNull(active.message)
            primary()()
            assertEquals(1, opens)
            stop()
            stop()
            assertStopped()
            assertEquals(listOf(0L), player.starts)
            assertEquals(1, closes)
        }

    @Test
    fun oldHomeStopCutsOutputAfterReviewedResumeAtSavedPosition() =
        exercise {
            val stop = primary()
            player.positionMs = 7050
            engine.dispatch(InterventionEvent.Tick)
            routes.update(AudioRoute.WIRED_HEADPHONES, setOf(2))
            engine.dispatch(InterventionEvent.RouteLost)
            assertNotNull(active.message)
            assertFalse(player.playing)

            home.onAction(home.uiState.value.playAction())
            assertTrue(player.playing)
            assertFalse(active.plan.voice)

            stop()

            assertStopped()
            assertEquals(listOf(0L, 7050L), player.starts)
        }

    @Test
    fun freshPlayAfterCompletionStartsOnceAndImmediateStopIsSynchronous() =
        exercise {
            engine.dispatch(InterventionEvent.SessionCompleted)
            val play = primary()
            play()
            play()
            assertEquals(listOf(0L, 0L), player.starts)
            primary()()
            play()
            assertStopped()
        }

    @Test
    fun repeatedMenuResumeCannotStartAgainAfterStopOrResumeAnotherExercise() =
        exercise {
            player.positionMs = 8150
            engine.dispatch(InterventionEvent.Tick)
            home.onAction(HomeAction.Pause)
            val resume = home.uiState.value.playAction()
            val stop = panelStop()
            home.onAction(resume)
            stop()
            home.onAction(resume)
            assertStopped()
            assertEquals(listOf(0L, 8150L), player.starts)
            primary()()
            home.onAction(HomeAction.Pause)
            home.onAction(resume)
            assertTrue(active.paused)
            home.onAction(home.uiState.value.playAction())
            assertTrue(player.playing)
        }

    @Test
    fun stalePlayAndResumeCannotAcceptAChangedOutput() =
        exercise {
            primary()()
            val play = primary()
            play()
            home.onAction(HomeAction.Pause)
            val resume = primary()
            val menu = home.uiState.value.playAction()
            routes.update(AudioRoute.BUILT_IN_SPEAKER)
            engine.dispatch(InterventionEvent.RouteLost)
            play()
            resume()
            home.onAction(menu)
            assertNotNull(active.message)
            assertFalse(player.playing)
            home.onAction(home.uiState.value.playAction())
            assertTrue(player.playing)
            assertFalse(active.plan.voice)
        }

    @Test
    fun stopWhileIdleInvalidatesOldPlayAndOffersFreshPlay() =
        exercise {
            primary()()
            val stale = primary()
            engine.dispatch(InterventionEvent.Stop)
            stale()
            assertStopped()
            primary()()
            assertTrue(player.playing)
        }

    @Test
    fun resumeOnlyAppliesToThePauseThatOfferedIt() =
        exercise {
            home.onAction(HomeAction.Pause)
            val resume = primary()
            resume()
            home.onAction(HomeAction.Pause)
            resume()
            assertTrue(active.paused)
            primary()()
            assertTrue(player.playing)
        }

    @Test
    fun silentStopSurvivesVisualPauseAndLatePollWithoutOutput() =
        exercise(SoundMode.SILENT) {
            val stop = primary()
            engine.dispatch(InterventionEvent.StopVisual)
            assertTrue(active.paused)
            stop()
            val stops = player.stops
            stop()
            tick(31000)
            assertStopped()
            assertEquals(stops, player.stops)
            assertEquals(emptyList<Long>(), player.starts)
            assertEquals(0, haptics.taps)
        }

    @Test
    fun tapsResumeKeepsPositionAndOldPanelStopCancelsLateCue() =
        exercise(SoundMode.TAPS) {
            tick(180)
            assertEquals(1, haptics.taps)
            tick(3100) // The 2940 ms cue has expired.
            assertEquals(1, haptics.taps)
            val stop = panelStop()
            engine.dispatch(InterventionEvent.StopVisual)
            tick(9000)
            assertEquals(1, haptics.taps)
            primary()()
            assertEquals(3100L, active.positionMs)
            stop()
            assertStopped()
            stop()
            tick(11700) // The next cue would have been 100 ms late, inside its delivery window.
            tick(35000)
            assertEquals(1, closes)
            assertEquals(1, haptics.taps)
            assertEquals(emptyList<Long>(), player.starts)
        }

    private fun exercise(
        mode: SoundMode = SoundMode.CENTERED,
        test: Fixture.() -> Unit,
    ) {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val fixture = Fixture(mode)
        try {
            fixture.primary()()
            fixture.test()
        } finally {
            fixture.home.viewModelScope.cancel()
            Dispatchers.resetMain()
        }
    }

    private class Fixture(mode: SoundMode) {
        val routes = AudioConnectionTracker().apply { update(AudioRoute.WIRED_HEADPHONES, setOf(1)) }
        private var now = 0L
        private val clock = MonotonicClock { now }
        val player = Player()
        val haptics = Haptics()
        val engine = DefaultInterventionCoordinator(DefaultSafetyGate(routes, clock), player, haptics, clock)
        val active get() = engine.state.value as Active
        var opens = 0
        var closes = 0
        val home = HomeViewModel(engine, routes, preferences(mode))

        fun primary() = home.uiState.value.primaryClick(home::onAction) { opens++ }

        // The Menu header and Settings option both use this production callback factory.
        fun panelStop() = checkNotNull(home.uiState.value.stopClick(home::onAction) { closes++ })

        fun tick(time: Long) {
            now = time
            engine.dispatch(InterventionEvent.Tick)
        }

        fun assertStopped() {
            assertEquals(InterventionState.Idle, engine.state.value)
            assertFalse(player.playing)
        }

        fun preservesOutcome(stop: () -> Unit) {
            engine.dispatch(InterventionEvent.SessionCompleted)
            val outcome = checkNotNull(home.uiState.value.outcomeRevision)
            home.onAction(HomeAction.Reflect("No change", outcome))
            stop()
            assertEquals("Completed outcome", InterventionState.OutcomeCheck, engine.state.value)
            assertEquals("Recorded feedback", "No change", home.uiState.value.feedback)
            assertEquals("Panel dismissals", 0, closes)
            assertEquals(outcome, home.uiState.value.outcomeRevision)
        }

        fun preservesReplacement(stop: () -> Unit) {
            engine.dispatch(InterventionEvent.SessionCompleted)
            primary()()
            val replacement = active
            stop()
            assertEquals("Replacement exercise", replacement, engine.state.value)
            assertTrue("Replacement output", player.playing)
            assertEquals("Panel dismissals", 0, closes)
            assertEquals(listOf(0L, 0L), player.starts)
        }
    }

    private class Player : GroundingPlayer {
        override var positionMs = 0L
        override var playing = false
        val starts = mutableListOf<Long>()
        var stops = 0

        override fun start(
            plan: CovePlan,
            fromMs: Long,
            expectedOutput: AudioConnection,
            interrupted: () -> Unit,
        ) {
            starts.add(fromMs)
            positionMs = fromMs
            playing = true
        }

        override fun say(prompt: Int) = error("Guide was off")

        override fun stop() {
            stops++
            playing = false
        }
    }

    private class Haptics : HapticPlayer {
        var taps = 0

        override fun tap() {
            taps++
        }

        override fun stop() = Unit
    }
}

private fun preferences(mode: SoundMode): SharedPreferences {
    val type = SharedPreferences::class.java
    return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
        check(method.name == "getAll")
        mapOf("mode" to mode.name, "gain" to 0.38f, "length" to 30, "taps" to false)
    } as SharedPreferences
}
