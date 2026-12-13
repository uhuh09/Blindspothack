package com.example.grounding.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.SessionWithFeedback
import com.example.grounding.core.preferences.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Observes encrypted local history and preferences to present a neutral, non-diagnostic
 * view of past sessions (architecture spec §13).
 */
@HiltViewModel
class InsightsViewModel
    @Inject
    constructor(
        private val historyRepository: LocalHistoryRepository,
        preferencesRepository: UserPreferencesRepository,
    ) : ViewModel() {
        val uiState: StateFlow<InsightsUiState> =
            combine(
                preferencesRepository.preferences,
                historyRepository.observeHistory(),
                historyRepository.observeRecentSafetyEvents(limit = MAX_DISPLAYED_SAFETY_EVENTS),
            ) { prefs, snapshot, safetyEvents ->
                InsightsUiState(
                    historyEnabled = prefs.historyEnabled,
                    sessions = snapshot.sessions,
                    profileSummaries = summarizeProfiles(snapshot.sessions),
                    recentSafetyEvents = safetyEvents,
                    unreadableRecordCount = snapshot.unreadableRecordCount,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

        fun onAction(action: InsightsAction) {
            when (action) {
                is InsightsAction.RemoveSessionClicked -> {
                    viewModelScope.launch {
                        historyRepository.deleteSession(action.sessionId)
                    }
                }
            }
        }

        private fun summarizeProfiles(sessions: List<SessionWithFeedback>): List<ProfilePreferenceSummary> =
            sessions
                .groupBy { it.session.profile }
                .map { (profile, items) ->
                    ProfilePreferenceSummary(
                        profile = profile,
                        sessionCount = items.size,
                        moreConnectedCount = items.count { it.feedback?.outcome == SessionOutcome.MORE_CONNECTED },
                        lessComfortableCount = items.count { it.feedback?.outcome == SessionOutcome.LESS_COMFORTABLE },
                    )
                }
                .sortedWith(
                    compareByDescending<ProfilePreferenceSummary> { it.moreConnectedCount }
                        .thenByDescending { it.sessionCount }
                        .thenBy { it.profile.ordinal },
                )

        companion object {
            private const val MAX_DISPLAYED_SAFETY_EVENTS = 10
        }
    }
