package com.example.grounding.feature.home

import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.BlockReason

/** Everything the Home screen renders. Immutable; produced only by [HomeViewModel]. */
data class HomeUiState(
    val sessionActive: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.NONE,
    val monitoringArmed: Boolean = false,
    val blockedReason: BlockReason? = null,
    val selectedProfile: GroundingProfile = GroundingProfile.STANDARD,
    val silentFallbackEnabled: Boolean = false,
)

/** Everything the user can do on Home. */
sealed interface HomeAction {
    data object GroundMeClicked : HomeAction

    data object SilentGroundingClicked : HomeAction

    data class ProfileSelected(val profile: GroundingProfile) : HomeAction

    data object DismissNoticeClicked : HomeAction

    data object OpenSupportClicked : HomeAction
}
