package com.example.grounding.feature.home

/** Everything the Home screen renders. Immutable; produced only by [HomeViewModel]. */
data class HomeUiState(
    val sessionActive: Boolean = false,
)

/** Everything the user can do on Home. */
sealed interface HomeAction {
    data object GroundMeClicked : HomeAction
}
