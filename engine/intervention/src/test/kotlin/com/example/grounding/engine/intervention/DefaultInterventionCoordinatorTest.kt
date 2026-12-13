package com.example.grounding.engine.intervention

import app.cash.turbine.test
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerCandidate
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.BlockReason
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import com.example.grounding.testing.FakeMonotonicClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class DefaultInterventionCoordinatorTest {
    private val clock = FakeMonotonicClock(currentMs = 1_000L)
    private val player = FakeGroundingPlayer()
    private val haptics = FakeHapticPlayer()
    private val safetyGate = FakeSafetyGate()
    private val transitions = mutableListOf<Triple<InterventionState, InterventionEvent, InterventionState>>()

    private val candidate =
        TriggerCandidate(
            id = "cand-1",
            createdAtMs = 1_000L,
            score = 80f,
            contributingFeatures = listOf("motion"),
        )

    private fun createCoordinator(
        gate: SafetyGate = safetyGate,
        cooldownMs: Long = 30_000L,
        observer: InterventionObserver = InterventionObserver.NoOp,
    ): DefaultInterventionCoordinator {
        var nextId = 0
        return DefaultInterventionCoordinator(
            safetyGate = gate,
            player = player,
            haptics = haptics,
            clock = clock,
            cooldownDurationMs = cooldownMs,
            sessionIdGenerator = { "s-${++nextId}" },
            observer = observer,
            onTransition = { from, event, to -> transitions += Triple(from, event, to) },
        )
    }

    @Test
    fun `starts in Idle with no active output or block reason`() {
        val coordinator = createCoordinator()

        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertNull(coordinator.activeOutput.value)
        assertNull(coordinator.lastBlockReason.value)
    }

    @Test
    fun `gain preview requires audio authorization and only accepts completion for the current preview`() {
        val coordinator = createCoordinator()
        val results = mutableListOf<Boolean>()
        val request = InterventionEvent.PreviewAudioGain(0.8f, GroundingProfile.GENTLE) { results += it }
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        coordinator.dispatch(request)

        assertEquals(listOf(false), results)
        assertTrue(player.startedSessions.isEmpty())
        assertTrue(haptics.startedPatterns.isEmpty())

        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.AUDIO)
        coordinator.dispatch(request)
        val active = coordinator.state.value as InterventionState.Active
        assertEquals(0.8f, active.previewGain)
        assertEquals(listOf(active.sessionId to GroundingProfile.GENTLE), player.startedSessions)
        coordinator.dispatch(InterventionEvent.AudioGainPreviewFinished("stale", audible = true))
        assertEquals(listOf(false), results)
        coordinator.dispatch(InterventionEvent.AudioGainPreviewFinished(active.sessionId, audible = true))
        assertEquals(listOf(false, true), results)
        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertNull(coordinator.activeOutput.value)

        coordinator.dispatch(request)
        coordinator.dispatch(InterventionEvent.RouteLost)
        assertEquals(listOf(false, true, false), results)
        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertNull(coordinator.activeOutput.value)
    }

    @Test
    fun `idle to monitoring and back when monitoring toggled`() {
        val coordinator = createCoordinator()

        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        assertEquals(InterventionState.Monitoring, coordinator.state.value)

        coordinator.dispatch(InterventionEvent.MonitoringDisabled)
        assertEquals(InterventionState.Idle, coordinator.state.value)
    }

    @Test
    fun `manual start visits Evaluating then Active and starts audio player when allowed`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.AUDIO)
        val coordinator = createCoordinator()

        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        assertEquals(
            InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL),
            coordinator.state.value,
        )
        assertEquals(AllowedOutput.AUDIO, coordinator.activeOutput.value)
        assertEquals(listOf("s-1" to GroundingProfile.STANDARD), player.startedSessions)
        assertTrue(haptics.startedPatterns.isEmpty())
        assertEquals(
            listOf(
                InterventionState.Idle to InterventionState.Evaluating,
                InterventionState.Evaluating to
                    InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL),
            ),
            transitions.map { it.first to it.third },
        )
    }

    @Test
    fun `manual start starts haptic player when safety gate allows haptics only`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator()

        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP))

        assertEquals(
            InterventionState.Active("s-1", GroundingProfile.SILENT, GroundingPhase.ARRIVAL),
            coordinator.state.value,
        )
        assertEquals(AllowedOutput.HAPTICS_ONLY, coordinator.activeOutput.value)
        assertTrue(player.startedSessions.isEmpty())
        assertEquals(listOf(HapticPattern.STEADY_PULSE), haptics.startedPatterns)
    }

    @Test
    fun `manual start blocked by safety gate never calls players and records block reason`() {
        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        val coordinator = createCoordinator()

        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertEquals(BlockReason.UNSAFE_ROUTE, coordinator.lastBlockReason.value)
        assertTrue(player.startedSessions.isEmpty())
        assertTrue(haptics.startedPatterns.isEmpty())

        coordinator.dispatch(InterventionEvent.ClearBlockReason)
        assertNull(coordinator.lastBlockReason.value)
    }

    @Test
    fun `manual start during monitoring returns to Monitoring when blocked`() {
        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)

        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        assertEquals(InterventionState.Monitoring, coordinator.state.value)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `manual start rejects AUTOMATIC_OFFER initiation source`() {
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.AUTOMATIC_OFFER))
    }

    @Test
    fun `candidate in Monitoring moves to Offered when allowed`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)

        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        assertEquals(InterventionState.Offered(candidate), coordinator.state.value)
        assertTrue(player.startedSessions.isEmpty())
        assertTrue(haptics.startedPatterns.isEmpty())
        assertEquals(
            InterventionRequest(InitiationSource.AUTOMATIC_OFFER, GroundingProfile.SILENT),
            safetyGate.requests.single(),
        )
    }

    @Test
    fun `candidate in Monitoring moves to Cooldown when suppressed by safety gate`() {
        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.SUSPECTED_DRIVING)
        val coordinator = createCoordinator(cooldownMs = 30_000L)
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)

        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        assertEquals(InterventionState.Cooldown(untilMs = 31_000L), coordinator.state.value)
        assertTrue(player.startedSessions.isEmpty())
        assertTrue(haptics.startedPatterns.isEmpty())
    }

    @Test
    fun `candidate ignored outside Monitoring`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator()

        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertTrue(safetyGate.requests.isEmpty())
    }

    @Test
    fun `offer accepted rechecks safety gate and starts active session`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.AUDIO)
        coordinator.dispatch(InterventionEvent.OfferAccepted)

        assertEquals(
            InterventionState.Active(
                sessionId = "s-1",
                profile = GroundingProfile.STANDARD,
                phase = GroundingPhase.ARRIVAL,
                initiationSource = InitiationSource.AUTOMATIC_OFFER,
            ),
            coordinator.state.value,
        )
        assertEquals(2, safetyGate.requests.size)
        assertEquals(listOf("s-1" to GroundingProfile.STANDARD), player.startedSessions)
    }

    @Test
    fun `offer accepted blocked on safety recheck enters Cooldown without playing`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator(cooldownMs = 30_000L)
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        coordinator.dispatch(InterventionEvent.OfferAccepted)

        assertEquals(InterventionState.Cooldown(untilMs = 31_000L), coordinator.state.value)
        assertEquals(BlockReason.UNSAFE_ROUTE, coordinator.lastBlockReason.value)
        assertTrue(player.startedSessions.isEmpty())
        assertTrue(haptics.startedPatterns.isEmpty())
    }

    @Test
    fun `offer dismissed and offer expired transition to Cooldown`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator(cooldownMs = 10_000L)
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        coordinator.dispatch(InterventionEvent.OfferDismissed)
        assertEquals(InterventionState.Cooldown(untilMs = 11_000L), coordinator.state.value)

        clock.advanceBy(10_000L)
        coordinator.dispatch(InterventionEvent.CooldownElapsed)
        assertEquals(InterventionState.Monitoring, coordinator.state.value)

        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))
        coordinator.dispatch(InterventionEvent.OfferExpired)
        assertEquals(InterventionState.Cooldown(untilMs = 21_000L), coordinator.state.value)
    }

    @Test
    fun `monitoring disabled immediately cancels Offered state`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.CandidateDetected(candidate))

        coordinator.dispatch(InterventionEvent.MonitoringDisabled)

        assertEquals(InterventionState.Idle, coordinator.state.value)
    }

    @Test
    fun `active session terminates to OutcomeCheck and stops outputs on Stop, RouteLost, Interrupted, and Completed`() {
        val terminationEvents =
            listOf(
                InterventionEvent.Stop,
                InterventionEvent.RouteLost,
                InterventionEvent.Interrupted,
                InterventionEvent.SessionCompleted,
            )

        for (termination in terminationEvents) {
            val coordinator = createCoordinator()
            val stopsBefore = player.stopCalls
            val hapticStopsBefore = haptics.stopCalls

            coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
            coordinator.dispatch(termination)

            assertEquals(
                InterventionState.OutcomeCheck("s-1", GroundingProfile.STANDARD, InitiationSource.APP),
                coordinator.state.value,
            )
            assertNull(coordinator.activeOutput.value)
            assertTrue("Expected player.stop() on $termination", player.stopCalls > stopsBefore)
            assertTrue("Expected haptics.stop() on $termination", haptics.stopCalls > hapticStopsBefore)
        }
    }

    @Test
    fun `phase changes only apply to matching active sessionId`() {
        val coordinator = createCoordinator()
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        coordinator.dispatch(InterventionEvent.PhaseChanged("wrong-id", GroundingPhase.REORIENTATION))
        assertEquals(
            GroundingPhase.ARRIVAL,
            (coordinator.state.value as InterventionState.Active).phase,
        )

        coordinator.dispatch(InterventionEvent.PhaseChanged("s-1", GroundingPhase.SPATIAL_ORIENTATION))
        assertEquals(
            GroundingPhase.SPATIAL_ORIENTATION,
            (coordinator.state.value as InterventionState.Active).phase,
        )
    }

    @Test
    fun `outcome submitted and skipped transition to Cooldown and then to Monitoring or Idle`() {
        val coordinator = createCoordinator(cooldownMs = 5_000L)
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.SessionCompleted)

        coordinator.dispatch(InterventionEvent.OutcomeSubmitted(SessionOutcome.MORE_CONNECTED))
        assertEquals(InterventionState.Cooldown(untilMs = 6_000L), coordinator.state.value)

        // Early CooldownElapsed must be ignored.
        clock.advanceBy(4_999L)
        coordinator.dispatch(InterventionEvent.CooldownElapsed)
        assertEquals(InterventionState.Cooldown(untilMs = 6_000L), coordinator.state.value)

        clock.advanceBy(1L)
        coordinator.dispatch(InterventionEvent.CooldownElapsed)
        assertEquals(InterventionState.Monitoring, coordinator.state.value)

        // When monitoring is disabled, OutcomeSkipped -> Cooldown -> Idle.
        coordinator.dispatch(InterventionEvent.MonitoringDisabled)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.Stop)
        coordinator.dispatch(InterventionEvent.OutcomeSkipped)
        assertEquals(InterventionState.Cooldown(untilMs = 11_000L), coordinator.state.value)

        clock.advanceBy(5_000L)
        coordinator.dispatch(InterventionEvent.CooldownElapsed)
        assertEquals(InterventionState.Idle, coordinator.state.value)
    }

    @Test
    fun `monitoring disabled exits Cooldown immediately to Idle`() {
        val coordinator = createCoordinator(cooldownMs = 30_000L)
        coordinator.dispatch(InterventionEvent.MonitoringEnabled)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.Stop)
        coordinator.dispatch(InterventionEvent.OutcomeSkipped)
        assertTrue(coordinator.state.value is InterventionState.Cooldown)

        coordinator.dispatch(InterventionEvent.MonitoringDisabled)

        assertEquals(InterventionState.Idle, coordinator.state.value)
    }

    @Test
    fun `manual start is always allowed during Cooldown and restores Cooldown if blocked`() {
        val coordinator = createCoordinator(cooldownMs = 30_000L)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.Stop)
        coordinator.dispatch(InterventionEvent.OutcomeSkipped)
        val cooldown = InterventionState.Cooldown(untilMs = 31_000L)
        assertEquals(cooldown, coordinator.state.value)

        // Blocked manual start restores Cooldown.
        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        assertEquals(cooldown, coordinator.state.value)

        // Allowed manual start during Cooldown starts Active session immediately.
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.AUDIO)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        assertTrue(coordinator.state.value is InterventionState.Active)
    }

    @Test
    fun `invalid events in each state are ignored safely`() {
        val coordinator = createCoordinator()

        // In Idle
        coordinator.dispatch(InterventionEvent.OfferAccepted)
        coordinator.dispatch(InterventionEvent.OfferDismissed)
        coordinator.dispatch(InterventionEvent.OfferExpired)
        coordinator.dispatch(InterventionEvent.SessionCompleted)
        coordinator.dispatch(InterventionEvent.Interrupted)
        coordinator.dispatch(InterventionEvent.OutcomeSubmitted(SessionOutcome.NOT_SURE))
        coordinator.dispatch(InterventionEvent.OutcomeSkipped)
        coordinator.dispatch(InterventionEvent.CooldownElapsed)
        assertEquals(InterventionState.Idle, coordinator.state.value)

        // In Active, a second ManualStart does not restart or disturb the session.
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.QUICK, InitiationSource.APP))
        assertEquals(
            InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL),
            coordinator.state.value,
        )
        assertEquals(1, player.startedSessions.size)
    }

    @Test
    fun `concurrent Stop preempts in-flight ManualStart before playback starts`() {
        val evaluationStarted = CountDownLatch(1)
        val allowEvaluationToFinish = CountDownLatch(1)
        val slowGate =
            object : SafetyGate {
                override fun evaluate(request: InterventionRequest): SafetyDecision {
                    evaluationStarted.countDown()
                    allowEvaluationToFinish.await(5, TimeUnit.SECONDS)
                    return SafetyDecision.Allow(AllowedOutput.AUDIO)
                }
            }
        val coordinator = createCoordinator(gate = slowGate)

        val startThread =
            thread {
                coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
            }

        assertTrue(evaluationStarted.await(5, TimeUnit.SECONDS))

        // Dispatch Stop concurrently while safety gate is evaluating.
        val stopThread =
            thread {
                coordinator.dispatch(InterventionEvent.Stop)
            }
        // Give Stop thread a brief moment to register preemptionEpoch before releasing slowGate.
        Thread.sleep(50)
        allowEvaluationToFinish.countDown()

        startThread.join(5_000)
        stopThread.join(5_000)

        assertEquals(InterventionState.Idle, coordinator.state.value)
        assertTrue("Playback must not start when preempted by Stop", player.startedSessions.isEmpty())
        assertTrue("Haptics must not start when preempted by Stop", haptics.startedPatterns.isEmpty())
    }

    @Test
    fun `stop during session allocation cancels the authorized start`() {
        lateinit var coordinator: DefaultInterventionCoordinator
        coordinator =
            DefaultInterventionCoordinator(
                safetyGate,
                player,
                haptics,
                clock,
                sessionIdGenerator = {
                    coordinator.dispatch(InterventionEvent.Stop)
                    "cancelled"
                },
            )
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
        assertTrue(player.startedSessions.isEmpty())
        assertNull(coordinator.activeOutput.value)
        assertEquals(InterventionState.Idle, coordinator.state.value)
    }

    @Test
    fun `route loss while publishing Active preempts haptics`() {
        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.HAPTICS_ONLY)
        lateinit var coordinator: DefaultInterventionCoordinator
        coordinator =
            DefaultInterventionCoordinator(
                safetyGate,
                player,
                haptics,
                clock,
                onTransition = { _, _, to ->
                    if (to is InterventionState.Active) coordinator.dispatch(InterventionEvent.RouteLost)
                },
            )
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.SILENT, InitiationSource.APP))
        assertTrue(haptics.startedPatterns.isEmpty())
        assertNull(coordinator.activeOutput.value)
    }

    @Test
    fun `state flow emits transitions cleanly under Turbine`() =
        runTest {
            val coordinator = createCoordinator(cooldownMs = 1_000L)

            coordinator.state.test {
                assertEquals(InterventionState.Idle, awaitItem())

                coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))
                assertEquals(InterventionState.Evaluating, awaitItem())
                assertEquals(
                    InterventionState.Active("s-1", GroundingProfile.STANDARD, GroundingPhase.ARRIVAL),
                    awaitItem(),
                )

                coordinator.dispatch(InterventionEvent.Stop)
                assertEquals(
                    InterventionState.OutcomeCheck("s-1", GroundingProfile.STANDARD, InitiationSource.APP),
                    awaitItem(),
                )

                coordinator.dispatch(InterventionEvent.OutcomeSkipped)
                assertEquals(InterventionState.Cooldown(untilMs = 2_000L), awaitItem())
            }
        }

    @Test
    fun `synchronous playback interruption records session start before end and feedback`() {
        val lifecycle = mutableListOf<String>()
        val observer =
            object : InterventionObserver {
                override fun onSessionStarted(
                    sessionId: String,
                    profile: GroundingProfile,
                    initiationSource: InitiationSource,
                    output: AllowedOutput,
                ) {
                    lifecycle += "start:$sessionId"
                }

                override fun onSessionEnded(
                    sessionId: String,
                    profile: GroundingProfile,
                    initiationSource: InitiationSource,
                    endReason: SessionEndReason,
                ) {
                    lifecycle += "end:$sessionId:$endReason"
                }

                override fun onOutcomeSubmitted(
                    sessionId: String,
                    outcome: SessionOutcome,
                    triggerRelevance: TriggerRelevance,
                ) {
                    lifecycle += "feedback:$sessionId"
                }
            }
        val coordinator = createCoordinator(observer = observer)
        player.onStart = { coordinator.dispatch(InterventionEvent.Interrupted) }

        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        assertEquals(InterventionState.OutcomeCheck("s-1", GroundingProfile.STANDARD), coordinator.state.value)
        assertNull(coordinator.activeOutput.value)
        coordinator.dispatch(InterventionEvent.OutcomeSubmitted(SessionOutcome.ABOUT_THE_SAME))
        assertEquals(listOf("start:s-1", "end:s-1:INTERRUPTED", "feedback:s-1"), lifecycle)
    }

    @Test
    fun `observer receives session start, end reason, outcome, and safety block callbacks in order`() {
        val log = mutableListOf<String>()
        val observer =
            object : InterventionObserver {
                override fun onSessionStarted(
                    sessionId: String,
                    profile: GroundingProfile,
                    initiationSource: InitiationSource,
                    output: AllowedOutput,
                ) {
                    log += "start:$sessionId:$profile:$initiationSource:$output"
                }

                override fun onSessionEnded(
                    sessionId: String,
                    profile: GroundingProfile,
                    initiationSource: InitiationSource,
                    endReason: SessionEndReason,
                ) {
                    log += "end:$sessionId:$endReason"
                }

                override fun onOutcomeSubmitted(
                    sessionId: String,
                    outcome: SessionOutcome,
                    triggerRelevance: TriggerRelevance,
                ) {
                    log += "outcome:$sessionId:$outcome:$triggerRelevance"
                }

                override fun onInterventionBlocked(
                    profile: GroundingProfile,
                    initiationSource: InitiationSource,
                    reason: BlockReason,
                ) {
                    log += "block:$profile:$initiationSource:$reason"
                }
            }
        val coordinator = createCoordinator(observer = observer)

        safetyGate.nextDecision = SafetyDecision.Block(BlockReason.UNSAFE_ROUTE)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.STANDARD, InitiationSource.APP))

        safetyGate.nextDecision = SafetyDecision.Allow(AllowedOutput.AUDIO)
        coordinator.dispatch(InterventionEvent.ManualStart(GroundingProfile.GENTLE, InitiationSource.APP))
        coordinator.dispatch(InterventionEvent.RouteLost)
        coordinator.dispatch(
            InterventionEvent.OutcomeSubmitted(SessionOutcome.ABOUT_THE_SAME, TriggerRelevance.NOT_NOW),
        )

        assertEquals(
            listOf(
                "block:STANDARD:APP:UNSAFE_ROUTE",
                "start:s-1:GENTLE:APP:AUDIO",
                "end:s-1:ROUTE_LOST",
                "outcome:s-1:ABOUT_THE_SAME:NOT_NOW",
            ),
            log,
        )
    }
}

private class FakeSafetyGate(
    var nextDecision: SafetyDecision = SafetyDecision.Allow(AllowedOutput.AUDIO),
) : SafetyGate {
    val requests = mutableListOf<InterventionRequest>()

    override fun evaluate(request: InterventionRequest): SafetyDecision {
        requests += request
        return nextDecision
    }
}

private class FakeGroundingPlayer : GroundingPlayer {
    val startedSessions = mutableListOf<Pair<String, GroundingProfile>>()
    var stopCalls: Int = 0
    var onStart: () -> Unit = {}

    override fun start(
        sessionId: String,
        profile: GroundingProfile,
    ) {
        startedSessions += sessionId to profile
        onStart()
    }

    override fun stop() {
        stopCalls++
    }
}

private class FakeHapticPlayer : HapticPlayer {
    val startedPatterns = mutableListOf<HapticPattern>()
    var stopCalls: Int = 0

    override fun start(pattern: HapticPattern) {
        startedPatterns += pattern
    }

    override fun stop() {
        stopCalls++
    }
}
