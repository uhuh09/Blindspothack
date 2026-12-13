package com.example.grounding.feature.grounding

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.displayNameRes
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.core.model.GroundingPhase
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.SessionOutcome
import com.example.grounding.core.model.TriggerRelevance
import com.example.grounding.engine.safety.AllowedOutput

/** Stateful entry point: wires [GroundingViewModel]. */
@Composable
fun GroundingRoute(
    modifier: Modifier = Modifier,
    viewModel: GroundingViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    GroundingScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

/**
 * Active session: minimal static visual anchor, current phase, eyes-free note, and
 * always-visible End session action (architecture spec §13). No flicker, parallax,
 * tunnel effects, or required breathing animation.
 */
@Composable
fun GroundingScreen(
    uiState: GroundingUiState,
    onAction: (GroundingAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        when (val mode = uiState.mode) {
            is GroundingScreenMode.Active -> ActiveSessionContent(mode = mode, onAction = onAction)
            is GroundingScreenMode.OutcomeCheck -> OutcomeCheckContent(mode = mode, onAction = onAction)
            GroundingScreenMode.Inactive -> Unit
        }
    }
}

@Composable
private fun ActiveSessionContent(
    mode: GroundingScreenMode.Active,
    onAction: (GroundingAction) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val outputLabel =
                stringResource(
                    if (mode.output == AllowedOutput.HAPTICS_ONLY || mode.profile == GroundingProfile.SILENT) {
                        R.string.feature_grounding_output_haptics
                    } else {
                        R.string.feature_grounding_output_audio
                    },
                )
            val profileLabel = stringResource(mode.profile.displayNameRes())
            Text(
                text = stringResource(R.string.feature_grounding_session_header_format, profileLabel, outputLabel),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(phaseLabelRes(mode.phase)),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            StaticVisualAnchor()
            Text(
                text = stringResource(R.string.feature_grounding_eyes_free_note),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
        }

        Button(
            onClick = { onAction(GroundingAction.EndSessionClicked) },
            shape = RoundedCornerShape(24.dp),
            colors =
                ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                ),
            // Large, always-visible immediate stop control (architecture spec §11, §13).
            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp),
        ) {
            Text(
                text = stringResource(R.string.feature_grounding_end_session),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
private fun StaticVisualAnchor() {
    val outerColor = MaterialTheme.colorScheme.surface
    val innerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val coreColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    val description = stringResource(R.string.feature_grounding_anchor_description)

    Canvas(
        modifier =
            Modifier
                .size(180.dp)
                .semantics { contentDescription = description },
    ) {
        drawCircle(color = outerColor, radius = size.minDimension * 0.50f)
        drawCircle(color = innerColor, radius = size.minDimension * 0.34f)
        drawCircle(color = coreColor, radius = size.minDimension * 0.16f)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OutcomeCheckContent(
    mode: GroundingScreenMode.OutcomeCheck,
    onAction: (GroundingAction) -> Unit,
) {
    val options =
        listOf(
            SessionOutcome.MORE_CONNECTED to R.string.feature_grounding_outcome_more_connected,
            SessionOutcome.ABOUT_THE_SAME to R.string.feature_grounding_outcome_about_same,
            SessionOutcome.LESS_COMFORTABLE to R.string.feature_grounding_outcome_less_comfortable,
            SessionOutcome.NOT_SURE to R.string.feature_grounding_outcome_not_sure,
        )

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.feature_grounding_outcome_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(mode.profile.displayNameRes()),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
        )

        if (mode.askTriggerRelevance) {
            val relevanceOptions =
                listOf(
                    TriggerRelevance.NEEDED to R.string.feature_grounding_relevance_needed,
                    TriggerRelevance.NOT_NEEDED to R.string.feature_grounding_relevance_not_needed,
                    TriggerRelevance.NOT_NOW to R.string.feature_grounding_relevance_not_now,
                )
            Text(
                text = stringResource(R.string.feature_grounding_relevance_prompt),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                relevanceOptions.forEach { (relevance, labelRes) ->
                    FilterChip(
                        selected = mode.selectedTriggerRelevance == relevance,
                        onClick = { onAction(GroundingAction.TriggerRelevanceSelected(relevance)) },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.feature_grounding_outcome_prompt),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f),
        )

        Spacer(modifier = Modifier.heightIn(min = 4.dp))

        options.forEach { (outcome, labelRes) ->
            OutlinedButton(
                onClick = { onAction(GroundingAction.OutcomeSelected(outcome)) },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) {
                Text(
                    text = stringResource(labelRes),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }

        Spacer(modifier = Modifier.weight(1f, fill = true))

        TextButton(
            onClick = { onAction(GroundingAction.SkipOutcomeClicked) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Text(
                text = stringResource(R.string.feature_grounding_outcome_skip),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

private fun phaseLabelRes(phase: GroundingPhase): Int =
    when (phase) {
        GroundingPhase.ARRIVAL -> R.string.feature_grounding_phase_arrival
        GroundingPhase.SPATIAL_ORIENTATION -> R.string.feature_grounding_phase_spatial
        GroundingPhase.SENSORY_GROUNDING -> R.string.feature_grounding_phase_sensory
        GroundingPhase.REORIENTATION -> R.string.feature_grounding_phase_reorientation
    }

@Preview
@Composable
private fun GroundingActivePreview() {
    GroundingTheme {
        GroundingScreen(
            uiState =
                GroundingUiState(
                    mode =
                        GroundingScreenMode.Active(
                            profile = GroundingProfile.STANDARD,
                            phase = GroundingPhase.SPATIAL_ORIENTATION,
                            output = AllowedOutput.AUDIO,
                        ),
                ),
            onAction = {},
        )
    }
}

@Preview
@Composable
private fun GroundingOutcomePreview() {
    GroundingTheme {
        GroundingScreen(
            uiState =
                GroundingUiState(
                    mode =
                        GroundingScreenMode.OutcomeCheck(
                            profile = GroundingProfile.STANDARD,
                            askTriggerRelevance = true,
                            selectedTriggerRelevance = TriggerRelevance.NEEDED,
                        ),
                ),
            onAction = {},
        )
    }
}
