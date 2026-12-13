package com.example.grounding.feature.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.displayNameRes
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.GroundingSessionRecord
import com.example.grounding.core.model.InitiationSource
import com.example.grounding.core.model.SafetyEventKind
import com.example.grounding.core.model.SafetyEventRecord
import com.example.grounding.core.model.SessionEndReason
import com.example.grounding.core.model.SessionFeedbackRecord
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.SessionWithFeedback
import java.text.DateFormat
import java.util.Date

/** Stateful entry point: wires [InsightsViewModel]. */
@Composable
fun InsightsRoute(
    modifier: Modifier = Modifier,
    viewModel: InsightsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    InsightsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

/**
 * Optional local history and neutral profile preferences summary.
 * No diagnostic scores, no streaks, no gamification (architecture spec §13).
 */
@Composable
fun InsightsScreen(
    uiState: InsightsUiState,
    onAction: (InsightsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.feature_insights_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(R.string.feature_insights_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                    )
                }
            }

            if (!uiState.historyEnabled) {
                item(key = "history_paused") {
                    NoticeCard(
                        title = stringResource(R.string.feature_insights_history_paused_title),
                        body = stringResource(R.string.feature_insights_history_paused_body),
                    )
                }
            }

            if (uiState.unreadableRecordCount > 0) {
                item(key = "unreadable_notice") {
                    NoticeCard(
                        title = stringResource(R.string.feature_insights_title),
                        body = stringResource(R.string.feature_insights_unreadable_notice),
                    )
                }
            }

            if (uiState.profileSummaries.isNotEmpty()) {
                item(key = "preferences_heading") {
                    Text(
                        text = stringResource(R.string.feature_insights_preferences_heading),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                items(uiState.profileSummaries, key = { "summary_${it.profile.name}" }) { summary ->
                    ProfileSummaryCard(summary = summary)
                }
            }

            item(key = "sessions_heading") {
                Text(
                    text = stringResource(R.string.feature_insights_sessions_heading),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
            }

            if (uiState.sessions.isEmpty()) {
                item(key = "empty_sessions") {
                    NoticeCard(
                        title = stringResource(R.string.feature_insights_empty_title),
                        body = stringResource(R.string.feature_insights_empty_body),
                    )
                }
            } else {
                items(uiState.sessions, key = { it.session.id }) { item ->
                    SessionHistoryCard(
                        item = item,
                        formattedDate = dateFormatter.format(Date(item.session.startedAtEpochMs)),
                        onRemove = { onAction(InsightsAction.RemoveSessionClicked(item.session.id)) },
                    )
                }
            }

            if (uiState.recentSafetyEvents.isNotEmpty()) {
                item(key = "safety_heading") {
                    Text(
                        text = stringResource(R.string.feature_insights_safety_heading),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                items(uiState.recentSafetyEvents, key = { "safety_${it.id}" }) { event ->
                    SafetyEventCard(
                        event = event,
                        formattedDate = dateFormatter.format(Date(event.recordedAtEpochMs)),
                    )
                }
            }
        }
    }
}

@Composable
private fun NoticeCard(
    title: String,
    body: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
        }
    }
}

@Composable
private fun ProfileSummaryCard(summary: ProfilePreferenceSummary) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(summary.profile.displayNameRes()),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text =
                    stringResource(
                        R.string.feature_insights_profile_summary_format,
                        summary.sessionCount,
                        summary.moreConnectedCount,
                    ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
            if (summary.lessComfortableCount > 0) {
                Text(
                    text =
                        stringResource(
                            R.string.feature_insights_profile_discomfort_note,
                            summary.lessComfortableCount,
                        ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    item: SessionWithFeedback,
    formattedDate: String,
    onRemove: () -> Unit,
) {
    val session = item.session
    val outputLabel =
        stringResource(
            if (session.usedHapticsOnly) {
                R.string.feature_insights_output_haptics
            } else {
                R.string.feature_insights_output_audio
            },
        )
    val durationLabel =
        session.endedAtEpochMs?.let { endedAt ->
            val seconds = ((endedAt - session.startedAtEpochMs).coerceAtLeast(0L) / 1_000L).toInt()
            if (seconds >= 60) {
                stringResource(R.string.feature_insights_duration_minutes_format, (seconds + 30) / 60)
            } else {
                stringResource(R.string.feature_insights_duration_seconds_format, seconds.coerceAtLeast(1))
            }
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(session.profile.displayNameRes()),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    )
                }
                TextButton(
                    onClick = onRemove,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.feature_insights_remove_session))
                }
            }

            val metaLine =
                if (durationLabel != null) {
                    stringResource(R.string.feature_insights_session_meta_format, outputLabel, durationLabel)
                } else {
                    outputLabel
                }
            Text(
                text = metaLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )

            session.endReason?.let { reason ->
                Text(
                    text = stringResource(endReasonRes(reason)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
            }

            item.feedback?.let { feedback ->
                outcomeLabelRes(feedback.outcome)?.let { labelRes ->
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun SafetyEventCard(
    event: SafetyEventRecord,
    formattedDate: String,
) {
    val labelRes =
        when {
            event.kind == SafetyEventKind.ROUTE_LOST -> R.string.feature_insights_safety_route_lost
            event.reasonCode == "UNSAFE_ROUTE" -> R.string.feature_insights_safety_blocked_route
            event.reasonCode == "ACTIVE_CALL" -> R.string.feature_insights_safety_blocked_call
            else -> R.string.feature_insights_safety_blocked_other
        }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = formattedDate,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
        }
    }
}

private fun endReasonRes(reason: SessionEndReason): Int =
    when (reason) {
        SessionEndReason.COMPLETED -> R.string.feature_insights_end_completed
        SessionEndReason.USER_STOPPED -> R.string.feature_insights_end_stopped
        SessionEndReason.ROUTE_LOST -> R.string.feature_insights_end_route_lost
        SessionEndReason.INTERRUPTED -> R.string.feature_insights_end_interrupted
    }

private fun outcomeLabelRes(outcome: SessionOutcome): Int? =
    when (outcome) {
        SessionOutcome.MORE_CONNECTED -> R.string.feature_insights_outcome_more_connected
        SessionOutcome.ABOUT_THE_SAME -> R.string.feature_insights_outcome_about_same
        SessionOutcome.LESS_COMFORTABLE -> R.string.feature_insights_outcome_less_comfortable
        SessionOutcome.NOT_SURE -> R.string.feature_insights_outcome_not_sure
        SessionOutcome.SKIPPED -> null
    }

@Preview
@Composable
private fun InsightsScreenPreview() {
    GroundingTheme {
        InsightsScreen(
            uiState =
                InsightsUiState(
                    sessions =
                        listOf(
                            SessionWithFeedback(
                                session =
                                    GroundingSessionRecord(
                                        id = "s-1",
                                        startedAtEpochMs = 1_700_000_000_000L,
                                        endedAtEpochMs = 1_700_000_300_000L,
                                        profile = GroundingProfile.STANDARD,
                                        initiationSource = InitiationSource.APP,
                                        usedHapticsOnly = false,
                                        endReason = SessionEndReason.COMPLETED,
                                    ),
                                feedback =
                                    SessionFeedbackRecord(
                                        sessionId = "s-1",
                                        recordedAtEpochMs = 1_700_000_310_000L,
                                        outcome = SessionOutcome.MORE_CONNECTED,
                                    ),
                            ),
                        ),
                    profileSummaries =
                        listOf(
                            ProfilePreferenceSummary(
                                profile = GroundingProfile.STANDARD,
                                sessionCount = 3,
                                moreConnectedCount = 2,
                                lessComfortableCount = 0,
                            ),
                        ),
                ),
            onAction = {},
        )
    }
}
