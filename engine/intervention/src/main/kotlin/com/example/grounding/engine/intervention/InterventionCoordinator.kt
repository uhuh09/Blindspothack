package com.example.grounding.engine.intervention

import com.example.grounding.core.common.MonotonicClock
import com.example.grounding.core.model.CovePlan
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SoundMode
import com.example.grounding.engine.intervention.InterventionState.Active
import com.example.grounding.engine.safety.AllowedOutput
import com.example.grounding.engine.safety.AudioRouteSource
import com.example.grounding.engine.safety.InterventionRequest
import com.example.grounding.engine.safety.SafetyDecision
import com.example.grounding.engine.safety.SafetyGate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val AUDIO_OUTPUT_REVIEW = "Playback paused. Check your audio output before continuing."

interface InterventionCoordinator {
    val state: StateFlow<InterventionState>

    /** Changes on fresh Start and end (even Stop from Idle), but survives Pause and Resume. */
    val playbackRevisions: StateFlow<Long>
    val playbackRevision: Long get() = playbackRevisions.value

    fun dispatch(event: InterventionEvent)
}

/** A paused player has no device callback. Keep watching until the application stops. */
suspend fun InterventionCoordinator.observeVoiceConnection(routes: AudioRouteSource) {
    routes.connection.collect { connection ->
        val plan = (state.value as? Active)?.plan ?: return@collect
        if (plan.voice && plan.voiceConnection != connection.privateRevision) {
            dispatch(InterventionEvent.RouteLost)
        }
    }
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
    private val revisions = MutableStateFlow(0L)
    override val playbackRevisions = revisions.asStateFlow()
    private var cues = emptyList<Long>()
    private var next = 0
    private var prompt = 0
    private var nextTapFromMs = 0L
    private var nextPromptFromMs = 0L

    override fun dispatch(event: InterventionEvent) {
        val active = current.value as? Active
        when (event) {
            InterventionEvent.Stop, InterventionEvent.OutcomeSkipped, InterventionEvent.OutcomeSubmitted ->
                finish(InterventionState.Idle)
            is InterventionEvent.ManualStart ->
                if (active == null) {
                    revisions.value++
                    val plan =
                        if (event.profile ==
                            GroundingProfile.SILENT
                        ) {
                            event.plan.copy(mode = SoundMode.SILENT, voiceConnection = null)
                        } else {
                            event.plan
                        }
                    play(plan, 0, event.source)
                }
            InterventionEvent.Pause -> if (active?.paused == false) pause(active, null)
            InterventionEvent.Resume ->
                if (active?.paused == true) {
                    play(active.plan, active.positionMs, resume = active)
                }
            is InterventionEvent.ResumeFromShortcut ->
                if (active?.sessionId == event.sessionId && active.paused && active.message == null) {
                    play(active.plan, active.positionMs, resume = active)
                }
            InterventionEvent.StopVisual -> if (active != null && !active.plan.audible) pause(active, null)
            InterventionEvent.Interrupted, InterventionEvent.RouteLost ->
                if (active != null && active.plan.audible) {
                    pause(active.withoutVoice(), AUDIO_OUTPUT_REVIEW)
                }
            InterventionEvent.Tick -> if (active != null && !active.paused) tick(active)
            InterventionEvent.Next -> active?.let { play(it.plan, (it.step + 1) * it.plan.third) }
            InterventionEvent.Repeat -> active?.let { play(it.plan, it.step * it.plan.third) }
            InterventionEvent.Quiet ->
                active?.let {
                    play(
                        it.plan.copy(mode = SoundMode.SILENT, voiceConnection = null),
                        it.positionMs,
                    )
                }
            InterventionEvent.SessionCompleted -> if (active != null) finish(InterventionState.OutcomeCheck)
            else -> Unit // Sensor candidates and automatic offers cannot start playback.
        }
    }

    private fun Active.withoutVoice() =
        copy(profile = GroundingProfile.VOICE_FREE, plan = plan.copy(voiceConnection = null), audioConnection = null)

    private fun stopOutputs() {
        serial++
        player.stop()
        haptics.stop()
    }

    private fun finish(result: InterventionState) {
        revisions.value++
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
        resume: Active? = null,
    ) {
        if (offset >= plan.length) return finish(InterventionState.OutcomeCheck)
        val previous = current.value as? Active
        val exercise = playbackRevision
        stopOutputs()
        // Stop can be delivered synchronously while releasing the previous player.
        if (playbackRevision != exercise) return
        val generation = serial
        val profile =
            when {
                !plan.audible -> GroundingProfile.SILENT
                plan.voice -> GroundingProfile.STANDARD
                else -> GroundingProfile.VOICE_FREE
            }
        val active =
            Active(
                generation.toString(),
                profile,
                phase(plan, offset),
                plan,
                offset,
                exerciseRevision = exercise,
            )
        val request =
            InterventionRequest(source, profile, manualChimes = !plan.voice, voiceConnection = plan.voiceConnection)
        val decision = safetyGate.evaluate(request)
        // The synchronous route check may have already caused a pause or Stop.
        if (serial != generation) return
        val connection =
            (decision as? SafetyDecision.Allow)?.takeIf { it.output == AllowedOutput.AUDIO }?.audioConnection
        // Chimes may start on a speaker, but Resume and seeks must not silently switch to it.
        // Only an explicit in-app action can continue after the output warning.
        if (plan.audible && previous != null && previous.message == null &&
            (connection == null || previous.audioConnection != connection)
        ) {
            current.value = previous.withoutVoice().copy(paused = true, message = AUDIO_OUTPUT_REVIEW)
            return
        }
        // Only Resume continues a delivery history. Next and Repeat deliberately seek.
        if (resume == null) {
            nextTapFromMs = 0L
            nextPromptFromMs = 0L
        }
        if (decision !is SafetyDecision.Allow || (plan.audible && connection == null)) {
            val blocked =
                if (plan.voice && connection == null) {
                    ((current.value as? Active) ?: active).withoutVoice()
                } else {
                    active
                }
            current.value =
                blocked.copy(paused = true, message = "Audio unavailable. Check your headphones or choose silence.")
            return
        }
        base = clock.nowMs() - offset
        cues = plan.cues()
        // A route change can replace the score. Preserve the last delivered time across schedules.
        next = cues.count { it < maxOf(offset, nextTapFromMs) }
        prompt = (0..3).count { promptTime(it, plan) < maxOf(offset, nextPromptFromMs) }
        val approved = active.copy(audioConnection = connection)
        // Keep the existing Stop button valid until the resumed player has actually accepted the request.
        current.value =
            if (resume != null && plan.audible) approved.copy(sessionId = resume.sessionId) else approved
        if (!plan.audible || connection == null || serial != generation) return
        try {
            // Publishing the new state can synchronously change the route. A second query
            // can itself deliver Stop or an interruption, which must always take priority.
            if (resume != null) {
                val confirmed = safetyGate.evaluate(request)
                if (serial != generation) return
                if (confirmed != decision) {
                    pause(resume.withoutVoice(), AUDIO_OUTPUT_REVIEW)
                    return
                }
            }
            player.start(plan, offset, connection) {
                if (serial == generation) dispatch(InterventionEvent.Interrupted)
            }
            if (resume != null && serial == generation) current.value = approved
        } catch (_: RuntimeException) {
            // A failed preparation must not revive a stopped attempt or reauthorize speech.
            if (serial != generation) return
            if (resume != null) {
                pause(resume.withoutVoice(), AUDIO_OUTPUT_REVIEW)
            } else {
                pause(active.withoutVoice(), "Sound is unavailable. Try again or choose silence.")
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
        val generation = serial
        val plan = active.plan
        val time = if (plan.audible) player.positionMs else clock.nowMs() - base
        if (time >= plan.length) return finish(InterventionState.OutcomeCheck)
        if (plan.audible && !player.playing) return
        val updated = active.copy(positionMs = time.coerceAtLeast(0), phase = phase(plan, time))
        current.value = updated
        // An immediate state observer can stop, pause or replace playback during publication.
        if (serial != generation) return
        while (next < cues.size && cues[next] <= time) {
            val at = cues[next++]
            if (plan.vibrates && time - at <= 150) {
                nextTapFromMs = at + 1
                deliverCue(updated) { haptics.tap() }
                if (serial != generation) return
            }
        }
        // Skip every expired clip in this poll so the current one keeps its full window.
        while (plan.voice && plan.audible && prompt <= 3 && time >= promptTime(prompt, plan)) {
            val index = prompt++
            val at = promptTime(index, plan)
            if (time - at < 500) {
                nextPromptFromMs = at + 1
                deliverCue(updated) { player.say(index) }
                return
            }
        }
    }

    private inline fun deliverCue(
        active: Active,
        output: () -> Unit,
    ) {
        val generation = serial
        try {
            output()
        } catch (_: RuntimeException) {
            // A failed clip or vibration must not leave the track running or undo a synchronous Stop.
            if (generation != serial) return
            if (active.plan.audible) dispatch(InterventionEvent.Interrupted) else pause(active, null)
        }
    }
}
