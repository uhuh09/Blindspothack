package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.DefaultSafetyGate
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import kotlinx.coroutines.flow.MutableStateFlow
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

            override fun say(prompt: Int) = Unit

            override fun start(
                plan: CovePlan,
                fromMs: Long,
                interrupted: () -> Unit,
            ) {
                positionMs = fromMs
                playing = true
            }

            override fun stop() {
                playing = false
            }
        }
    private var taps = 0
    private val vibrator =
        object : HapticPlayer {
            override fun tap() {
                taps++
            }

            override fun stop() = Unit
        }
    private val routes =
        object : AudioRouteSource {
            override val route = MutableStateFlow(AudioRoute.BUILT_IN_SPEAKER)
        }
    private val gate = DefaultSafetyGate(routes, MonotonicClock { time })
    private val engine = DefaultInterventionCoordinator(gate, player, vibrator, MonotonicClock { time })

    private fun begin(plan: CovePlan) {
        engine.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP, plan))
    }

    @Test fun matchesTheSharedChimeSchedule() {
        assertEquals(listOf(180L, 2940L, 5700L, 8460L, 10180L, 14780L, 20000L, 27350L), CovePlan(30).cues())
        for (length in listOf(30, 90, 180)) {
            for (guided in listOf(true, false)) {
                val cues = CovePlan(length, voice = guided).cues()
                assertEquals(cues.sorted().distinct(), cues)
                assertTrue(cues.all { it < length * 1000 })
            }
        }
    }

    @Test fun restrictedVoiceAndNoSensorStarts() {
        begin(CovePlan(voice = true))
        assertFalse(player.playing)
        val request = InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.STANDARD)
        assertTrue(gate.evaluate(request) is SafetyDecision.Block)
        engine.dispatch(InterventionEvent.Quiet)
        assertFalse(player.playing)
        assertFalse((engine.state.value as InterventionState.Active).plan.audible)
    }

    @Test
    fun spokenCuesRequirePrivateOutputEvenOnResume() {
        routes.route.value = AudioRoute.BLUETOOTH_HEADPHONES
        begin(CovePlan(voice = true))
        assertTrue(player.playing)
        engine.dispatch(InterventionEvent.Pause)
        routes.route.value = AudioRoute.BUILT_IN_SPEAKER
        engine.dispatch(InterventionEvent.Resume)
        assertFalse(player.playing)
        engine.dispatch(InterventionEvent.Stop)
        routes.route.value = AudioRoute.SHARED_OR_UNKNOWN
        begin(CovePlan())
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
