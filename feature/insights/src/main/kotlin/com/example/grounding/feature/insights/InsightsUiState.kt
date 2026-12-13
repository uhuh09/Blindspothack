package com.example.grounding.feature.insights

import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionWithFeedback

/** Neutral per-profile count summary; never a diagnostic score or streak (architecture spec §13). */
data class ProfilePreferenceSummary(
    val profile: GroundingProfile,
    val sessionCount: Int,
    val moreConnectedCount: Int,
    val lessComfortableCount: Int,
)

/** Everything the Insights screen renders. Immutable; produced only by [InsightsViewModel]. */
data class InsightsUiState(
    val historyEnabled: Boolean = true,
    val sessions: List<SessionWithFeedback> = emptyList(),
    val profileSummaries: List<ProfilePreferenceSummary> = emptyList(),
    val recentSafetyEvents: List<SafetyEventRecord> = emptyList(),
    val unreadableRecordCount: Int = 0,
)

/** Everything the user can do on Insights. */
sealed interface InsightsAction {
    data class RemoveSessionClicked(val sessionId: String) : InsightsAction
}
