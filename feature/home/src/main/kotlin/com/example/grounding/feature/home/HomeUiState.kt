package com.example.grounding.feature.home

import com.example.grounding.core.model.CovePlan
import com.example.grounding.engine.intervention.InterventionState

data class HomeUiState(
    val plan: CovePlan = CovePlan(),
    val session: InterventionState = InterventionState.Idle,
    val privateConnection: Long? = null,
    val feedback: String? = null,
    val outcomeRevision: Long? = null,
    val voiceRevision: Long = 0L,
    val playbackRevision: Long = 0L,
) {
    val active get() = session as? InterventionState.Active
    val done get() = session == InterventionState.OutcomeCheck
    internal val primaryAction: PrimaryAction
        get() {
            val current = active ?: return PrimaryAction.START
            return when {
                !current.paused -> PrimaryAction.STOP
                current.message != null -> PrimaryAction.REVIEW
                else -> PrimaryAction.RESUME
            }
        }
}

internal fun HomeUiState.primaryClick(
    act: (HomeAction) -> Unit,
    menu: () -> Unit,
): () -> Unit =
    when (primaryAction) {
        PrimaryAction.START, PrimaryAction.RESUME -> ({ act(playAction()) })
        PrimaryAction.STOP -> checkNotNull(stopClick(act))
        PrimaryAction.REVIEW -> menu
    }

internal fun HomeUiState.playAction() = HomeAction.PlayFrom(playbackRevision, session)

internal fun HomeUiState.stopClick(
    act: (HomeAction) -> Unit,
    onStopped: () -> Unit = {},
): (() -> Unit)? {
    val exercise = active?.exerciseRevision ?: return null
    return { act(HomeAction.StopExercise(exercise, onStopped)) }
}

internal enum class PrimaryAction(val label: Int) {
    START(R.string.home_start_session),
    STOP(R.string.home_stop_session),
    RESUME(R.string.home_resume_session),
    REVIEW(R.string.home_check_output),
}

sealed interface HomeAction {
    data object Start : HomeAction

    data object Tile : HomeAction

    data class CheckInTaps(val revision: Long) : HomeAction

    data object Pause : HomeAction

    data object Next : HomeAction

    data object Repeat : HomeAction

    data object Quiet : HomeAction

    data object End : HomeAction

    data class PlayFrom(
        val revision: Long,
        val from: InterventionState,
    ) : HomeAction

    data class StopExercise(
        val exerciseRevision: Long,
        val onStopped: () -> Unit,
    ) : HomeAction

    data class ConfirmVoice(
        val connection: Long,
        val revision: Long,
    ) : HomeAction

    data class Change(
        val update: (CovePlan) -> CovePlan,
    ) : HomeAction

    data class Reflect(
        val choice: String,
        val revision: Long,
    ) : HomeAction
}
