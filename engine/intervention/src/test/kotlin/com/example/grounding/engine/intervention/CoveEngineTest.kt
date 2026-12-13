package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioConnection
import com.example.grounding.engine.safety.AudioConnectionTracker
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.engine.safety.DefaultSafetyGate
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoveEngineTest {
    private var time = 0L
    private val player =
        object : GroundingPlayer {
            override var positionMs = 0L
            override var playing = false
            val starts = mutableListOf<CovePlan>()
            lateinit var approved: AudioConnection
            val prompts = mutableListOf<Int>()
            lateinit var interrupt: () -> Unit
            var onStart: () -> Unit = {}
            var onSay: () -> Unit = {}

            override fun say(prompt: Int) {
                onSay()
                prompts.add(prompt)
            }

            override fun start(
                plan: CovePlan,
                fromMs: Long,
                expectedOutput: AudioConnection,
                interrupted: () -> Unit,
            ) {
                approved = expectedOutput
                starts.add(plan)
                interrupt = interrupted
                positionMs = fromMs
                playing = true
                onStart()
            }

            override fun stop() {
                playing = false
            }
        }
    private var taps = 0
    private val vibrator =
        object : HapticPlayer {
            var vibrating = false
            var onTap: () -> Unit = {}

            override fun tap() {
                taps++
                vibrating = true
                onTap()
            }

            override fun stop() {
                vibrating = false
            }
        }
    private val routes = AudioConnectionTracker().apply { update(AudioRoute.BUILT_IN_SPEAKER) }
    private val gate = DefaultSafetyGate(routes, MonotonicClock { time })
    private val engine = DefaultInterventionCoordinator(gate, player, vibrator, MonotonicClock { time })

    private fun begin(plan: CovePlan) {
        engine.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP, plan))
    }

    private fun beginGuided() {
        val headphones = routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(10))
        begin(CovePlan(30, voiceConnection = headphones.privateRevision, taps = true))
    }

    private fun tickAt(ms: Long) {
        player.positionMs = ms
        engine.dispatch(InterventionEvent.Tick)
    }

    private fun playFirstPromptAndTap() {
        tickAt(0)
        tickAt(3000)
        assertEquals(listOf(0), player.prompts)
        assertEquals(1, taps)
    }

    private fun assertNoMoreGuidedOutput(
        expected: InterventionState,
        starts: Int,
    ) {
        assertFalse(player.playing)
        assertFalse(vibrator.vibrating)
        // Simulate late playhead updates at the next prompt, a tap and the end of the track.
        for (ms in listOf(10000L, 20000L, 30000L)) {
            tickAt(ms)
            assertEquals(expected, engine.state.value)
            assertEquals(starts, player.starts.size)
            assertEquals(listOf(0), player.prompts)
            assertEquals(1, taps)
        }
    }

    @Test fun matchesTheSharedChimeSchedule() {
        assertEquals(listOf(180L, 2940L, 5700L, 8460L, 10180L, 14780L, 20000L, 27350L), CovePlan(30).cues())
        for (length in listOf(30, 90, 180)) {
            for (guided in listOf(true, false)) {
                val cues = CovePlan(length, voiceConnection = if (guided) 1L else null).cues()
                assertEquals(cues.sorted().distinct(), cues)
                assertTrue(cues.all { it < length * 1000 })
            }
        }
    }

    @Test
    fun guidedRoomHasOneOptionalTapThenOnlyTheClosingPrompt() {
        val revision = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1)).privateRevision
        for (length in CovePlan.supportedDurations) {
            val plan = CovePlan(length, voiceConnection = revision, taps = true)
            val room = 2 * plan.third
            assertTrue(plan.cues().none { it in (room - 2000) until room })
            assertEquals(listOf(room), plan.cues().filter { it >= room })
            val previous = taps
            player.prompts.clear()
            begin(plan)
            tickAt(0)
            tickAt(plan.third)
            tickAt(room)
            tickAt(room + 100)
            tickAt(plan.length - 2650)
            assertEquals(previous + 1, taps)
            assertEquals(listOf(0, 1, 2, 3), player.prompts)
            engine.dispatch(InterventionEvent.Stop)
        }
    }

    @Test
    fun aLatePollSkipsExpiredGuidanceAndStillDeliversTheCurrentPromptOnce() {
        val revision = routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1)).privateRevision
        for (length in CovePlan.supportedDurations) {
            for (mode in listOf(SoundMode.SPATIAL, SoundMode.CENTERED)) {
                val plan = CovePlan(length, mode, voiceConnection = revision, taps = true)
                val prompts = listOf(0L, plan.third, 2 * plan.third, plan.length - 2650)
                for ((index, at) in prompts.withIndex()) {
                    for (late in listOf(499L, 500L)) {
                        player.prompts.clear()
                        begin(plan)
                        // No earlier polls. Waiting one more tick would miss the 499 ms case.
                        tickAt(at + late)
                        val expected = if (late == 499L) listOf(index) else emptyList()
                        assertEquals("At $at + $late ms", expected, player.prompts)
                        tickAt(at + late + 40)
                        assertEquals(expected, player.prompts)
                        assertEquals(0, taps)
                        engine.dispatch(InterventionEvent.Stop)
                    }
                }
            }
        }
    }

    @Test
    fun tapDeadlineIsInclusiveAndSilentSeeksNeverProduceOutput() {
        for (length in CovePlan.supportedDurations) {
            for (mode in listOf(SoundMode.TAPS, SoundMode.SILENT)) {
                for (late in listOf(150L, 151L)) {
                    val plan = CovePlan(length, mode)
                    val initialTaps = taps
                    val base = time
                    begin(plan)
                    for (at in plan.cues()) {
                        time = base + at + late
                        engine.dispatch(InterventionEvent.Tick)
                        engine.dispatch(InterventionEvent.Tick)
                    }
                    val count = if (mode == SoundMode.TAPS && late == 150L) plan.cues().size else 0
                    assertEquals(initialTaps + count, taps)
                    engine.dispatch(InterventionEvent.Repeat)
                    engine.dispatch(InterventionEvent.Tick)
                    val replayed = if (mode == SoundMode.TAPS) 1 else 0
                    assertEquals(initialTaps + count + replayed, taps)
                    engine.dispatch(InterventionEvent.Next)
                    assertEquals(InterventionState.OutcomeCheck, engine.state.value)
                    engine.dispatch(InterventionEvent.Stop)
                }
            }
        }
        assertTrue(player.starts.isEmpty())
        assertTrue(player.prompts.isEmpty())
    }

    @Test
    fun seekingToASectionStartsThereAndOnlyRepeatRearmsItsBoundary() {
        val revision = requireNotNull(routes.update(AudioRoute.WIRED_HEADPHONES, setOf(1)).privateRevision)
        for (length in CovePlan.supportedDurations) {
            for (mode in listOf(SoundMode.SPATIAL, SoundMode.CENTERED)) {
                for (voice in listOf(null, revision)) {
                    val plan = CovePlan(length, mode, voiceConnection = voice, taps = true)
                    val initialTaps = taps
                    player.prompts.clear()
                    begin(plan)
                    for (step in 1..2) {
                        engine.dispatch(InterventionEvent.Next)
                        assertEquals(step * plan.third, player.positionMs)
                        engine.dispatch(InterventionEvent.Tick)
                    }
                    engine.dispatch(InterventionEvent.Pause)
                    engine.dispatch(InterventionEvent.Resume)
                    engine.dispatch(InterventionEvent.Tick)
                    assertEquals(initialTaps + 1, taps)
                    assertEquals(if (voice != null) listOf(1, 2) else emptyList<Int>(), player.prompts)

                    tickAt(plan.length - 3000)
                    engine.dispatch(InterventionEvent.Repeat)
                    assertEquals(2 * plan.third, player.positionMs)
                    engine.dispatch(InterventionEvent.Tick)
                    assertEquals(initialTaps + 2, taps)
                    assertEquals(if (voice != null) listOf(1, 2, 2) else emptyList<Int>(), player.prompts)
                    engine.dispatch(InterventionEvent.Stop)
                }
            }
        }
    }

    @Test fun restrictedVoiceAndNoSensorStarts() {
        begin(CovePlan(voiceConnection = 1L))
        assertFalse(player.playing)
        val request = InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.STANDARD)
        assertTrue(gate.evaluate(request) is SafetyDecision.Block)
        engine.dispatch(InterventionEvent.Quiet)
        assertFalse(player.playing)
        assertFalse((engine.state.value as InterventionState.Active).plan.audible)
    }

    @Test
    fun spokenCuesRequirePrivateOutputEvenOnResume() {
        beginGuided()
        assertTrue(player.playing)
        engine.dispatch(InterventionEvent.Pause)
        routes.update(AudioRoute.BUILT_IN_SPEAKER)
        engine.dispatch(InterventionEvent.Resume)
        assertFalse(player.playing)
        engine.dispatch(InterventionEvent.Stop)
        routes.update(AudioRoute.SHARED_OR_UNKNOWN)
        begin(CovePlan())
        assertFalse(player.playing)
    }

    @Test
    fun delayedInterruptionAfterStopCannotReviveOutput() {
        beginGuided()
        playFirstPromptAndTap()
        val delayed = player.interrupt
        engine.dispatch(InterventionEvent.Stop)
        delayed()
        assertNoMoreGuidedOutput(InterventionState.Idle, starts = 1)
    }

    @Test
    fun onlyTheCurrentCallbackCanInterruptANewSession() {
        beginGuided()
        val delayed = player.interrupt
        engine.dispatch(InterventionEvent.Stop)
        beginGuided()
        val second = engine.state.value
        delayed()
        assertEquals(second, engine.state.value)
        assertTrue(player.playing)
        assertEquals(2, player.starts.size)
        assertTrue(player.prompts.isEmpty())
        assertEquals(0, taps)

        playFirstPromptAndTap()
        player.interrupt()
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertFalse(paused.plan.voice)
        assertNoMoreGuidedOutput(paused, starts = 2)
    }

    @Test
    fun routeLossClearsVoiceAndRequiresExplicitResume() {
        beginGuided()
        playFirstPromptAndTap()
        val delayed = player.interrupt
        routes.update(AudioRoute.BUILT_IN_SPEAKER)
        engine.dispatch(InterventionEvent.RouteLost)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertFalse(paused.plan.voice)
        assertEquals(3000L, paused.positionMs)

        routes.update(AudioRoute.BLUETOOTH_HEADPHONES)
        assertNoMoreGuidedOutput(paused, starts = 1)

        engine.dispatch(InterventionEvent.Resume)
        delayed()
        assertTrue(player.playing)
        assertEquals(2, player.starts.size)
        assertEquals(3000L, player.positionMs)
        assertFalse(player.starts.last().voice)
        tickAt(10000)
        assertEquals(listOf(0), player.prompts)
    }

    @Test
    fun disconnectDuringManualPauseRevokesVoiceBeforeHeadphonesReturn() =
        runTest {
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { engine.observeVoiceConnection(routes) }
            beginGuided()
            playFirstPromptAndTap()
            engine.dispatch(InterventionEvent.Pause)
            // No player callback. The observer can see just the final value after a quick reconnect.
            routes.update(AudioRoute.BUILT_IN_SPEAKER)
            routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(10))
            yield()
            val paused = engine.state.value as InterventionState.Active
            assertTrue(paused.paused)
            assertFalse(paused.plan.voice)
            assertEquals(GroundingProfile.VOICE_FREE, paused.profile)
            assertNoMoreGuidedOutput(paused, starts = 1)

            engine.dispatch(InterventionEvent.Resume)
            assertEquals(2, player.starts.size)
            assertEquals(3000L, player.positionMs)
            assertFalse(player.starts.last().voice)
            tickAt(10000)
            assertEquals(listOf(0), player.prompts)
        }

    @Test
    fun swappedHeadphonesBlockPlaybackBeforeObserversRun() {
        for (event in listOf(InterventionEvent.Resume, InterventionEvent.Next, InterventionEvent.Repeat)) {
            beginGuided()
            tickAt(3000)
            engine.dispatch(InterventionEvent.Pause)
            val starts = player.starts.size
            routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(11))
            engine.dispatch(event)
            val paused = engine.state.value as InterventionState.Active
            assertTrue(paused.paused)
            assertEquals(3000L, paused.positionMs)
            assertFalse(paused.plan.voice)
            assertFalse(player.playing)
            assertEquals(starts, player.starts.size)
            engine.dispatch(InterventionEvent.Stop)
        }
        assertTrue(player.prompts.isEmpty())
    }

    @Test
    fun tileCannotStartGuidanceWithAnOldConfirmation() {
        beginGuided()
        val original = player.starts.single()
        engine.dispatch(InterventionEvent.Stop)
        routes.removed(listOf(10))
        routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(10))
        engine.dispatch(
            InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.QUICK_SETTINGS_TILE, original),
        )
        assertFalse(player.playing)
        assertEquals(1, player.starts.size)
        assertFalse((engine.state.value as InterventionState.Active).plan.voice)
    }

    @Test
    fun refusedOutputAtPlayerPreparationKeepsThePauseAndDropsVoice() {
        beginGuided()
        tickAt(7_050)
        engine.dispatch(InterventionEvent.Pause)
        val original = engine.state.value as InterventionState.Active
        player.onStart = {
            assertEquals(original.audioConnection, player.approved)
            routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(11))
            check(player.approved == routes.currentConnection())
        }

        engine.dispatch(InterventionEvent.ResumeFromShortcut(original.sessionId))
        val blocked = engine.state.value as InterventionState.Active
        assertEquals(original.sessionId, blocked.sessionId)
        assertEquals(original.positionMs, blocked.positionMs)
        assertTrue(blocked.paused && blocked.message != null)
        assertFalse(blocked.plan.voice)
        assertFalse(player.playing)
        engine.dispatch(InterventionEvent.ResumeFromShortcut(original.sessionId))
        assertEquals(2, player.starts.size)
        assertEquals(blocked, engine.state.value)
    }

    @Test
    fun unchangedHeadphonesKeepVoiceAfterExplicitResume() {
        beginGuided()
        engine.dispatch(InterventionEvent.Pause)
        routes.update(AudioRoute.BLUETOOTH_HEADPHONES, setOf(10))
        engine.dispatch(InterventionEvent.Resume)
        assertTrue(player.playing)
        assertTrue(player.starts.last().voice)
        tickAt(0)
        assertEquals(listOf(0), player.prompts)
    }

    @Test
    fun observingRouteChangesLeavesSilentTapsAndManualChimesAlone() =
        runTest {
            backgroundScope.launch(start = CoroutineStart.UNDISPATCHED) { engine.observeVoiceConnection(routes) }
            for (mode in listOf(SoundMode.SILENT, SoundMode.TAPS, SoundMode.CENTERED)) {
                routes.update(AudioRoute.BUILT_IN_SPEAKER)
                begin(CovePlan(30, mode))
                val original = engine.state.value as InterventionState.Active
                assertFalse(original.paused)
                routes.update(AudioRoute.WIRED_HEADPHONES, setOf(12))
                yield()
                assertEquals(original, engine.state.value)
                engine.dispatch(InterventionEvent.Stop)
            }
        }

    @Test
    fun stopWhileCheckingTheOutputTakesPrecedenceOverEitherDecision() {
        val allowed = SafetyDecision.Allow(AllowedOutput.AUDIO)
        for (decision in listOf(allowed, SafetyDecision.Block(BlockReason.UNSAFE_ROUTE))) {
            lateinit var coordinator: InterventionCoordinator
            val gate =
                object : SafetyGate {
                    override fun evaluate(request: InterventionRequest): SafetyDecision {
                        coordinator.dispatch(InterventionEvent.Stop)
                        return decision
                    }
                }
            coordinator = DefaultInterventionCoordinator(gate, player, vibrator, MonotonicClock { time })
            coordinator.dispatch(
                InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP, CovePlan()),
            )
            assertEquals(InterventionState.Idle, coordinator.state.value)
            assertTrue(player.starts.isEmpty())
        }
    }

    @Test
    fun manualPauseIgnoresQueuedInterruptionAndTicks() {
        beginGuided()
        playFirstPromptAndTap()
        val delayed = player.interrupt
        engine.dispatch(InterventionEvent.Pause)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        delayed()
        assertNoMoreGuidedOutput(paused, starts = 1)
    }

    @Test
    fun resumeDoesNotReplayDeliveredGuidanceButRepeatStillDoes() {
        beginGuided()
        tickAt(0)
        tickAt(10000)
        engine.dispatch(InterventionEvent.Pause)
        engine.dispatch(InterventionEvent.Resume)
        tickAt(10000)
        assertEquals(listOf(0, 1), player.prompts)

        engine.dispatch(InterventionEvent.Repeat)
        tickAt(10000)
        assertEquals(listOf(0, 1, 1), player.prompts)
        engine.dispatch(InterventionEvent.Next)
        engine.dispatch(InterventionEvent.Pause)
        engine.dispatch(InterventionEvent.Resume)
        tickAt(20000)
        assertEquals(listOf(0, 1, 1, 2), player.prompts)
    }

    @Test
    fun tapsOnlyResumeAtAnExactCueWaitsForTheNextCue() {
        begin(CovePlan(30, SoundMode.TAPS))
        time = 180
        engine.dispatch(InterventionEvent.Tick)
        engine.dispatch(InterventionEvent.StopVisual)
        time += 30000
        engine.dispatch(InterventionEvent.Resume)
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(1, taps)
        time += 2760
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(2, taps)
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun interruptedGuidanceDoesNotRepeatTheSharedTapWhenResumedAsChimes() {
        beginGuided()
        tickAt(20000)
        assertEquals(1, taps)
        assertEquals(listOf(2), player.prompts) // The room prompt was due before the interruption.
        player.interrupt()
        engine.dispatch(InterventionEvent.Resume)
        assertFalse(player.starts.last().voice)
        tickAt(20000)
        assertEquals(1, taps)
        tickAt(27350)
        assertEquals(2, taps)
        assertEquals(listOf(2), player.prompts)
    }

    @Test
    fun synchronousStopOnPositionUpdateCancelsTheRestOfTheTick() =
        runTest {
            beginGuided()
            tickAt(0)
            tickAt(10000)
            // A main-thread state observer may stop immediately, before dispatch(Tick) returns.
            backgroundScope.launch(Dispatchers.Unconfined) {
                engine.state.first { it is InterventionState.Active && it.positionMs == 20000L }
                engine.dispatch(InterventionEvent.Stop)
            }
            tickAt(20000)
            assertEquals(InterventionState.Idle, engine.state.value)
            assertFalse(player.playing)
            assertEquals(0, taps)
            assertEquals(listOf(0, 1), player.prompts)
        }

    @Test
    fun speechFailureStopsTheTrackWithoutRestoringVoiceOrOverridingStop() {
        beginGuided()
        player.onSay = { error("Clip playback failed") }
        tickAt(0)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertFalse(paused.plan.voice)
        assertFalse(player.playing)
        tickAt(10000)
        assertTrue(player.prompts.isEmpty())

        engine.dispatch(InterventionEvent.Stop)
        beginGuided()
        player.onSay = {
            engine.dispatch(InterventionEvent.Stop)
            error("Clip invalidated by Stop")
        }
        tickAt(0)
        assertEquals(InterventionState.Idle, engine.state.value)
        assertFalse(player.playing)
    }

    @Test
    fun tapFailurePausesInsteadOfLeavingOutputRunning() {
        begin(CovePlan(30, SoundMode.TAPS))
        vibrator.onTap = { throw SecurityException("Vibration unavailable") }
        time = 180
        engine.dispatch(InterventionEvent.Tick)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertEquals(180L, paused.positionMs)
        assertFalse(vibrator.vibrating)
        assertFalse(player.playing)
        assertTrue(player.starts.isEmpty())
        engine.dispatch(InterventionEvent.Stop)
        assertEquals(InterventionState.Idle, engine.state.value)
    }

    @Test
    fun interruptionFromTapCancelsTheVoiceDueInTheSameTick() {
        beginGuided()
        tickAt(0)
        tickAt(10000)
        vibrator.onTap = { player.interrupt() }
        tickAt(20000)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertFalse(paused.plan.voice)
        assertFalse(player.playing)
        assertFalse(vibrator.vibrating)
        assertEquals(listOf(0, 1), player.prompts)
    }

    @Test
    fun pausedTapsIgnoreClockTicksEvenPastTheEnd() {
        begin(CovePlan(30, SoundMode.TAPS))
        time = 180
        engine.dispatch(InterventionEvent.Tick)
        engine.dispatch(InterventionEvent.Pause)
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertEquals(180L, paused.positionMs)
        time = 2940
        engine.dispatch(InterventionEvent.Tick)
        time = 31000
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(paused, engine.state.value)
        assertFalse(vibrator.vibrating)
        assertEquals(1, taps)
        assertTrue(player.starts.isEmpty())
    }

    @Test
    fun failedStartStopsPartialPlaybackAndIgnoresLateInterruption() {
        player.onStart = { error("Audio focus denied") }
        beginGuided()
        val failed = engine.state.value as InterventionState.Active
        assertTrue(failed.paused)
        assertFalse(failed.message.isNullOrBlank())
        val delayed = player.interrupt
        delayed()
        tickAt(0)
        tickAt(3000)
        tickAt(30000)
        assertEquals(failed, engine.state.value)
        assertFalse(player.playing)
        assertEquals(1, player.starts.size)
        assertTrue(player.prompts.isEmpty())
        assertEquals(0, taps)

        player.onStart = {}
        engine.dispatch(InterventionEvent.Resume)
        delayed()
        assertTrue(player.playing)
        assertEquals(2, player.starts.size)
    }

    @Test
    fun startupExceptionAfterInterruptionCannotRestoreVoice() {
        player.onStart = {
            player.interrupt()
            error("Preparation failed after focus loss")
        }
        beginGuided()
        val paused = engine.state.value as InterventionState.Active
        assertTrue(paused.paused)
        assertFalse(paused.plan.voice)
        assertFalse(player.playing)

        player.onStart = {}
        engine.dispatch(InterventionEvent.Resume)
        tickAt(0)
        assertTrue(player.playing)
        assertFalse(player.starts.last().voice)
        assertTrue(player.prompts.isEmpty())
    }

    @Test
    fun startupExceptionAfterStopCannotRestoreTheSession() {
        player.onStart = {
            engine.dispatch(InterventionEvent.Stop)
            error("Preparation failed after Stop")
        }
        beginGuided()
        assertEquals(InterventionState.Idle, engine.state.value)
        engine.dispatch(InterventionEvent.Resume)
        assertEquals(1, player.starts.size)
        assertFalse(player.playing)
    }

    @Test
    fun tapsCanRunAloneAndNeverBurst() {
        begin(CovePlan(30, SoundMode.TAPS))
        assertFalse(player.playing)
        time = 190
        engine.dispatch(InterventionEvent.Tick)
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(1, taps)
        time = 20004
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(2, taps)
        time = 30000
        engine.dispatch(InterventionEvent.Tick)
        assertEquals(InterventionState.OutcomeCheck, engine.state.value)
    }

    @Test fun pauseSeekAndStopAreAuthoritative() {
        begin(CovePlan(30))
        engine.dispatch(InterventionEvent.Next)
        assertEquals(10000L, player.positionMs)
        engine.dispatch(InterventionEvent.RouteLost)
        assertFalse(player.playing)
        engine.dispatch(InterventionEvent.Tick)
        assertFalse(player.playing)
        engine.dispatch(InterventionEvent.Resume)
        assertTrue(player.playing)
        engine.dispatch(InterventionEvent.Stop)
        engine.dispatch(InterventionEvent.Resume)
        assertFalse(player.playing)
        assertEquals(InterventionState.Idle, engine.state.value)
    }
}
