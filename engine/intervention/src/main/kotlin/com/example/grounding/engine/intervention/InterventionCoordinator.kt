package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface InterventionCoordinator {
    val state: StateFlow<InterventionState>

    fun dispatch(event: InterventionEvent)
}

/** Single writer. UI, playback and timer callbacks all dispatch on the main thread. */
class DefaultInterventionCoordinator(
    private val safetyGate: SafetyGate,
    private val player: GroundingPlayer,
    private val haptics: HapticPlayer,
    private val clock: MonotonicClock,
) : InterventionCoordinator {
    private val current = MutableStateFlow<InterventionState>(InterventionState.Idle)
    override val state = current.asStateFlow()
    private var base = 0L
    private var serial = 0L
    private var cues = emptyList<Long>()
    private var next = 0
    private var prompt = 0

    override fun dispatch(event: InterventionEvent) {
        val active = current.value as? Active
        when (event) {
            InterventionEvent.Stop, InterventionEvent.OutcomeSkipped, InterventionEvent.OutcomeSubmitted ->
                finish(InterventionState.Idle)
            is InterventionEvent.ManualStart ->
                if (active == null) {
                    val plan =
                        if (event.profile ==
                            GroundingProfile.SILENT
                        ) {
                            event.plan.copy(mode = SoundMode.SILENT, voice = false)
                        } else {
                            event.plan
                        }
                    play(plan, 0, event.source)
                }
            InterventionEvent.Pause -> active?.let { pause(it, null) }
            InterventionEvent.Resume -> if (active?.paused == true) play(active.plan, active.positionMs)
            InterventionEvent.StopVisual -> if (active != null && !active.plan.audible) pause(active, null)
            InterventionEvent.Interrupted, InterventionEvent.RouteLost ->
                if (active != null && active.plan.audible) {
                    pause(
                        active.copy(plan = active.plan.copy(voice = false)),
                        "Playback paused. Check your audio output before continuing.",
                    )
                }
            InterventionEvent.Tick -> if (active != null && !active.paused) tick(active)
            InterventionEvent.Next -> active?.let { play(it.plan, (it.step + 1) * it.plan.third) }
            InterventionEvent.Repeat -> active?.let { play(it.plan, it.step * it.plan.third) }
            InterventionEvent.Quiet ->
                active?.let {
                    play(
                        it.plan.copy(mode = SoundMode.SILENT, voice = false),
                        it.positionMs,
                    )
                }
            InterventionEvent.SessionCompleted -> if (active != null) finish(InterventionState.OutcomeCheck)
            else -> Unit // Sensor candidates and automatic offers cannot start playback.
        }
    }

    private fun stopOutputs() {
        serial++
        player.stop()
        haptics.stop()
    }

    private fun finish(result: InterventionState) {
        stopOutputs()
        current.value = result
    }

    private fun pause(
        session: Active,
        message: String?,
    ) {
        stopOutputs()
        current.value = session.copy(paused = true, message = message)
    }

    private fun play(
        plan: CovePlan,
        offset: Long,
        source: InitiationSource = InitiationSource.APP,
    ) {
        if (offset >= plan.length) return finish(InterventionState.OutcomeCheck)
        stopOutputs()
        val generation = serial
        val profile =
            when {
                !plan.audible -> GroundingProfile.SILENT
                plan.voice -> GroundingProfile.STANDARD
                else -> GroundingProfile.VOICE_FREE
            }
        val active = Active(generation.toString(), profile, phase(plan, offset), plan, offset)
        val decision = safetyGate.evaluate(InterventionRequest(source, profile, manualChimes = !plan.voice))
        if (decision !is SafetyDecision.Allow || (plan.audible && decision.output != AllowedOutput.AUDIO)) {
            current.value =
                active.copy(paused = true, message = "Audio unavailable. Check your headphones or choose silence.")
            return
        }
        base = clock.nowMs() - offset
        cues = plan.cues()
        next = cues.count { it < offset }
        prompt = (0..3).count { promptTime(it, plan) < offset }
        current.value = active
        if (plan.audible) {
            try {
                player.start(plan, offset) {
                    if (serial == generation) dispatch(InterventionEvent.Interrupted)
                }
            } catch (_: RuntimeException) {
                pause(active, "Sound is unavailable. Try again or choose silence.")
            }
        }
    }

    private fun phase(
        plan: CovePlan,
        ms: Long,
    ) = when {
        ms < plan.third -> GroundingPhase.SPATIAL_ORIENTATION
        ms < 2 * plan.third -> GroundingPhase.SENSORY_GROUNDING
        else -> GroundingPhase.REORIENTATION
    }

    private fun promptTime(
        index: Int,
        plan: CovePlan,
    ) = if (index == 3) plan.length - 2650 else index * plan.third

    private fun tick(active: Active) {
        val plan = active.plan
        val time = if (plan.audible) player.positionMs else clock.nowMs() - base
        if (time >= plan.length) return finish(InterventionState.OutcomeCheck)
        if (plan.audible && !player.playing) return
        current.value = active.copy(positionMs = time.coerceAtLeast(0), phase = phase(plan, time))
        while (next < cues.size && cues[next] <= time) {
            if (plan.vibrates && time - cues[next] <= 150) haptics.tap()
            next++
        }
        if (plan.voice && plan.audible && prompt <= 3 && time >= promptTime(prompt, plan)) {
            val index = prompt++
            if (time - promptTime(index, plan) < 500) player.say(index)
        }
    }
}
