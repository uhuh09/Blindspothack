package com.example.grounding.feature.support

/** Offline-accessible crisis resource entry (architecture spec §11). */
data class CrisisResource(
    val id: String,
    val phoneNumber: String,
    val supportsCall: Boolean,
    val supportsText: Boolean,
)

/** Everything the Support screen renders. Immutable; produced by [SupportViewModel]. */
data class SupportUiState(
    val resources: List<CrisisResource> = DEFAULT_RESOURCES,
) {
    companion object {
        const val LIFELINE_988_ID = "us_988"
        const val CANADIAN_TEXT_LINE_ID = "canada_text_line"
        const val CRISIS_TEXT_LINE_ID = "crisis_text_line"

        val DEFAULT_RESOURCES: List<CrisisResource> =
            listOf(
                CrisisResource(
                    id = LIFELINE_988_ID,
                    phoneNumber = "988",
                    supportsCall = true,
                    supportsText = true,
                ),
                CrisisResource(
                    id = CANADIAN_TEXT_LINE_ID,
                    phoneNumber = "686868",
                    supportsCall = false,
                    supportsText = true,
                ),
                CrisisResource(
                    id = CRISIS_TEXT_LINE_ID,
                    phoneNumber = "741741",
                    supportsCall = false,
                    supportsText = true,
                ),
            )
    }
}

/** Everything the user can do on the Support screen. */
sealed interface SupportAction {
    data object BackClicked : SupportAction

    data class DialNumberClicked(
        val phoneNumber: String,
    ) : SupportAction

    data class TextNumberClicked(
        val phoneNumber: String,
    ) : SupportAction
}
