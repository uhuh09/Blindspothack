package com.example.grounding.app.service

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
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
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.DefaultSafetyGate
import com.example.grounding.engine.safety.SafetyContext
import com.example.grounding.engine.safety.SafetyContextProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackControlsTest {
    private val player =
        object : GroundingPlayer {
            override var positionMs = 0L
            override var playing = false
            val starts = mutableListOf<Pair<CovePlan, Long>>()
            var interruptOnPrepare = false

            override fun start(
                plan: CovePlan,
                fromMs: Long,
                expectedOutput: AudioConnection,
                interrupted: () -> Unit,
            ) {
                starts.add(plan to fromMs)
                positionMs = fromMs
                playing = true
                if (interruptOnPrepare) interrupted()
            }

            override fun say(prompt: Int) = error("A locked start must not speak")

            override fun stop() {
                playing = false
            }
        }
    private val haptics =
        object : HapticPlayer {
            override fun tap() = error("No taps expected")

            override fun stop() = Unit
        }
    private val clock = MonotonicClock { 0L }
    private val routes = AudioConnectionTracker().apply { update(AudioRoute.BUILT_IN_SPEAKER) }
    private var call = false
    private val gate = DefaultSafetyGate(routes, clock, SafetyContextProvider { SafetyContext(activeCall = call) })
    private val engine = DefaultInterventionCoordinator(gate, player, haptics, clock)
    private val controls = PlaybackControls(engine, routes)
    private var now = 0L
    private val pending = LockedStart(engine, routes, MonotonicClock { now })
    private val active get() = engine.state.value as Active

    private fun start(): String {
        controls.tile(null) { CovePlan() }
        assertTrue(controls.attach(active))
        return active.sessionId
    }

    @Test
    fun onlyLatestTapCanStartOnceAndNeverWithVoice() {
        val old = pending.issue()
        val current = pending.issue()
        assertNull(pending.consume(old, true) { error("Superseded tap") })
        val saved = CovePlan(mode = SoundMode.CENTERED, duration = 180, gain = 0.17f)
        val session = pending.consume(current, true) { saved.copy(voiceConnection = 123L) }
        assertEquals(active.sessionId, session)
        engine.dispatch(InterventionEvent.Stop)
        assertNull(pending.consume(current, true) { error("Already consumed") })
        assertEquals(listOf(saved to 0L), player.starts)
    }

    @Test
    fun noStartAfterUnlockTimeoutOrProcessRecreation() {
        val tap = pending.issue()
        assertNull(pending.consume(tap, false) { error("Already unlocked") })
        assertNull(pending.consume(tap, true) { error("No replay after locking again") })
        val delayed = pending.issue()
        now += 2501
        assertNull(pending.consume(delayed, true) { error("Expired") })
        val recreated = LockedStart(engine, routes, clock)
        assertNull(recreated.consume(pending.issue(), true) { error("No stored tap") })
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun discardedTapsDoNotProbeTheOutputAgain() {
        var queries = 0
        val source =
            object : AudioRouteSource by routes {
                override fun currentConnection() = connection.value.also { queries++ }
            }
        val launch = LockedStart(engine, source, MonotonicClock { now })
        val delayed = launch.issue()
        now += 2501
        assertNull(launch.consume(delayed, true) { error("Expired tap") })
        val cancelled = launch.issue()
        engine.dispatch(InterventionEvent.Stop)
        assertNull(launch.consume(cancelled, true) { error("Cancelled tap") })
        assertEquals(2, queries)
    }

    @Test
    fun swappingOrRemovingHeadphonesDuringLaunchCancelsTheTap() {
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val first = pending.issue()
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(2))
        assertNull(pending.consume(first, true) { error("Different headphones") })
        val second = pending.issue()
        routes.update(AudioRoute.BUILT_IN_SPEAKER)
        assertNull(pending.consume(second, true) { error("Lost headphones") })
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun newSessionDuringLaunchCannotBeReplaced() {
        val tap = pending.issue()
        val id = start()
        controls.command(id, InterventionEvent.Pause)
        assertNull(pending.consume(tap, true) { error("Session already exists") })
        assertEquals(id, active.sessionId)
        assertTrue(active.paused)
        assertEquals(1, player.starts.size)
    }

    @Test
    fun stopInvalidatesAnEarlierTapEvenIfTheEngineIsIdleAgain() {
        val delayed = pending.issue()
        val id = start()
        controls.command(id, InterventionEvent.Stop)
        assertEquals(InterventionState.Idle, engine.state.value)
        assertNull(pending.consume(delayed, true) { CovePlan() })
        assertFalse(player.playing)
        assertEquals(1, player.starts.size)
        assertNotNull(pending.consume(pending.issue(), true) { CovePlan() })
        assertEquals(2, player.starts.size)
    }

    @Test
    fun stopDuringPreferenceReadCancelsLockedPlayback() {
        val result =
            pending.consume(pending.issue(), true) {
                engine.dispatch(InterventionEvent.Stop)
                CovePlan()
            }
        assertNull(result)
        assertEquals(InterventionState.Idle, engine.state.value)
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun headsetRemovalDuringPreferenceReadDoesNotStartOnTheSpeaker() {
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val result =
            pending.consume(pending.issue(), true) {
                routes.update(AudioRoute.BUILT_IN_SPEAKER)
                CovePlan()
            }
        assertNull(result)
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun slowPreferenceReadCannotOutliveTheTileTap() {
        val result =
            pending.consume(pending.issue(), true) {
                now += 2501
                CovePlan()
            }
        assertNull(result)
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun routeQueryInterruptingResumeCannotClearTheNewWarning() {
        val source =
            object : AudioRouteSource by routes {
                override fun currentConnection() =
                    connection.value.also { engine.dispatch(InterventionEvent.Interrupted) }
            }
        val media = PlaybackControls(engine, source)
        val id = start()
        assertTrue(media.attach(active))
        media.command(id, InterventionEvent.Pause)
        media.command(id, InterventionEvent.Resume)
        assertTrue(active.paused)
        assertNotNull(active.message)
        assertEquals(1, player.starts.size)
        media.command(id, InterventionEvent.Stop)
        assertEquals(InterventionState.Idle, engine.state.value)
    }

    @Test
    fun newerTapDuringPreferenceReadIsTheOnlyOneAllowedToStart() {
        var fresh: String? = null
        val stale =
            pending.consume(pending.issue(), true) {
                fresh = pending.issue()
                CovePlan()
            }
        assertNull(stale)
        assertTrue(player.starts.isEmpty())
        assertNotNull(pending.consume(fresh, true) { CovePlan() })
        assertEquals(1, player.starts.size)
    }

    @Test
    fun oldPlayCannotResumeAReplacementPausedDuringTheRouteCheck() {
        val source =
            object : AudioRouteSource by routes {
                override fun currentConnection() =
                    connection.value.also {
                        engine.dispatch(InterventionEvent.Stop)
                        val replacement = start()
                        controls.command(replacement, InterventionEvent.Pause)
                    }
            }
        val media = PlaybackControls(engine, source)
        val id = start()
        assertTrue(media.attach(active))
        media.command(id, InterventionEvent.Pause)
        media.command(id, InterventionEvent.Resume)
        assertFalse(id == active.sessionId)
        assertTrue(active.paused)
        assertEquals(2, player.starts.size)
        assertFalse(player.playing)
    }

    @Test
    fun finalSoundChoiceAndCallCheckStillApplyDuringLaunch() {
        for (mode in listOf(SoundMode.SILENT, SoundMode.TAPS)) {
            assertNull(pending.consume(pending.issue(), true) { CovePlan(mode = mode) })
        }
        val tap = pending.issue()
        call = true
        assertNull(pending.consume(tap, true) { CovePlan() })
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun lockedStartUsesSavedAudioOnceWithoutVoice() {
        val plan = CovePlan(duration = 30, mode = SoundMode.CENTERED, gain = 0.14f)
        controls.tile(null) { plan.copy(voiceConnection = 123) }
        controls.tile(null) { error("An active session must not be replaced") }
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(listOf(plan to 0L), player.starts)
    }

    @Test
    fun silentAndTapsStayIdleAndTemporarySilenceCannotBeOverridden() {
        for (mode in listOf(SoundMode.SILENT, SoundMode.TAPS)) {
            controls.tile(null) { CovePlan(mode = mode) }
            assertEquals(InterventionState.Idle, engine.state.value)
        }
        val id = start()
        engine.dispatch(InterventionEvent.Quiet)
        engine.dispatch(InterventionEvent.StopVisual)
        controls.command(id, InterventionEvent.Resume)
        controls.tile(active.sessionId) { CovePlan() }
        assertFalse(controls.attach(active))
        assertFalse(player.playing)
        assertEquals(1, player.starts.size)
    }

    @Test
    fun playResumesAtThePausePositionAndIgnoresDuplicateCommands() {
        val id = start()
        player.positionMs = 7050L
        engine.dispatch(InterventionEvent.Tick)
        controls.command(id, InterventionEvent.Pause)
        assertTrue(active.paused)
        assertTrue(controls.attach(active))
        controls.command(id, InterventionEvent.Resume)
        controls.command(id, InterventionEvent.Resume)
        assertEquals(listOf(0L, 7050L), player.starts.map { it.second })
        assertFalse(active.paused)
    }

    @Test
    fun delayedPlayCannotUndoStopOrControlAnotherSession() {
        val id = start()
        controls.command(id, InterventionEvent.Stop)
        controls.tile(id) { error("A stale resume is not a new start") }
        controls.command(id, InterventionEvent.Resume)
        assertEquals(InterventionState.Idle, engine.state.value)
        start()
        controls.command(id, InterventionEvent.Stop)
        controls.command(id, InterventionEvent.Pause)
        assertTrue(player.playing)
        assertEquals(2, player.starts.size)
    }

    @Test
    fun serviceTeardownInterruptsOnlyItsOwnPlayerAndDisarmsQueuedCommands() {
        val id = start()
        controls.detach()
        assertFalse(player.playing)
        assertTrue(active.paused)
        assertNotNull(active.message)
        assertFalse(controls.owns(active))
        controls.command(id, InterventionEvent.Resume)
        controls.command(id, InterventionEvent.Stop)
        assertEquals(id, active.sessionId)
        assertEquals(1, player.starts.size)
    }

    @Test
    fun lateTeardownCannotPauseAReplacementSession() {
        val first = start()
        controls.command(first, InterventionEvent.Stop)
        val replacement = PlaybackControls(engine, routes)
        replacement.tile(null) { CovePlan() }
        assertTrue(replacement.attach(active))
        controls.detach()
        assertTrue(player.playing)
        assertFalse(active.paused)
        assertTrue(replacement.owns(active))
    }

    @Test
    fun pausedServiceExpiryCannotResumeAndKeepsTheSavedPosition() {
        val id = start()
        player.positionMs = 4270L
        engine.dispatch(InterventionEvent.Tick)
        controls.command(id, InterventionEvent.Pause)
        val paused = active
        controls.detach()
        controls.command(id, InterventionEvent.Resume)
        assertEquals(paused, active)
        assertEquals(4270L, active.positionMs)
        assertEquals(1, player.starts.size)
    }

    @Test
    fun interruptedSessionRequiresReviewEvenAfterRepeatedPauseOrTilePress() {
        val id = start()
        engine.dispatch(InterventionEvent.Interrupted)
        controls.command(id, InterventionEvent.Pause)
        controls.command(id, InterventionEvent.Resume)
        controls.tile(id) { CovePlan() }
        assertNotNull(active.message)
        assertFalse(controls.attach(active))
        assertFalse(player.playing)
        assertTrue(controls.owns(active))
        controls.command(id, InterventionEvent.Stop)
        assertEquals(InterventionState.Idle, engine.state.value)
    }

    @Test
    fun interruptionWhileTheWidgetPreparesKeepsTheOriginalStopAvailable() {
        val id = start()
        controls.command(id, InterventionEvent.Pause)
        player.interruptOnPrepare = true
        engine.dispatch(InterventionEvent.ResumeFromShortcut(id))

        assertTrue(active.paused)
        assertNotNull(active.message)
        assertFalse(player.playing)
        assertTrue(controls.owns(active))
        controls.command(id, InterventionEvent.Stop)
        assertEquals(InterventionState.Idle, engine.state.value)
    }

    @Test
    fun pausedHeadphoneLossCannotResumeOntoSpeaker() {
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val id = start()
        controls.command(id, InterventionEvent.Pause)
        routes.update(AudioRoute.BUILT_IN_SPEAKER)
        controls.tile(id) { CovePlan() }
        assertNotNull(active.message)
        assertFalse(player.playing)
    }

    @Test
    fun sameCategorySwapAndMissingRouteHistoryBothFailClosed() {
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1))
        val id = start()
        controls.command(id, InterventionEvent.Pause)
        val recreated = PlaybackControls(engine, routes)
        assertFalse(recreated.attach(active))
        recreated.tile(id) { CovePlan() }
        assertFalse(player.playing)
        routes.update(AudioRoute.WIRED_HEADPHONES, setOf(2))
        controls.command(id, InterventionEvent.Resume)
        assertNotNull(active.message)
        assertFalse(player.playing)
    }

    @Test
    fun unknownRouteBlocksStartAndCallBlocksResume() {
        routes.update(AudioRoute.SHARED_OR_UNKNOWN)
        controls.tile(null) { CovePlan() }
        assertTrue(player.starts.isEmpty())
        engine.dispatch(InterventionEvent.Stop)
        routes.update(AudioRoute.BUILT_IN_SPEAKER)
        val id = start()
        controls.command(id, InterventionEvent.Pause)
        call = true
        controls.tile(id) { CovePlan() }
        assertTrue(active.paused)
        assertFalse(player.playing)
        assertEquals(1, player.starts.size)
    }
}
