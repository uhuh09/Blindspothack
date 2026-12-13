package com.example.grounding.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grounding.core.designsystem.descriptionRes
import com.example.grounding.core.designsystem.displayNameRes
import com.example.grounding.core.designsystem.durationLabelRes
import com.example.grounding.core.designsystem.theme.GroundingTheme
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.engine.safety.AudioRoute
import com.example.grounding.engine.safety.BlockReason

/** Stateful entry point: wires the ViewModel. Keep logic out of here. */
@Composable
fun HomeRoute(
    modifier: Modifier = Modifier,
    onOpenSupport: () -> Unit = {},
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(
        uiState = uiState,
        onAction = { action ->
            if (action == HomeAction.OpenSupportClicked) {
                onOpenSupport()
            } else {
                viewModel.onAction(action)
            }
        },
        modifier = modifier,
    )
}

/** Stateless and previewable. Takes state in, sends actions out. */
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.feature_home_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.feature_home_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                )
            }

            StatusSummaryCard(
                audioRoute = uiState.audioRoute,
                monitoringArmed = uiState.monitoringArmed,
                silentFallbackEnabled = uiState.silentFallbackEnabled,
            )

            ProfileSelectorRow(
                selectedProfile = uiState.selectedProfile,
                onSelect = { onAction(HomeAction.ProfileSelected(it)) },
            )

            uiState.blockedReason?.let { reason ->
                BlockedNoticeCard(
                    reason = reason,
                    onStartSilent = { onAction(HomeAction.SilentGroundingClicked) },
                    onDismiss = { onAction(HomeAction.DismissNoticeClicked) },
                )
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))

            if (uiState.sessionActive) {
                Text(
                    text = stringResource(R.string.feature_home_session_active),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            } else {
                val profileName = stringResource(uiState.selectedProfile.displayNameRes())
                val profileDuration = stringResource(uiState.selectedProfile.durationLabelRes())
                Button(
                    onClick = { onAction(HomeAction.GroundMeClicked) },
                    shape = RoundedCornerShape(24.dp),
                    // Large touch target (architecture spec §13).
                    modifier = Modifier.fillMaxWidth().heightIn(min = 80.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.feature_home_ground_me),
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text =
                                stringResource(
                                    R.string.feature_home_ground_me_subtitle_format,
                                    profileName,
                                    profileDuration,
                                ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                if (uiState.selectedProfile != GroundingProfile.SILENT) {
                    OutlinedButton(
                        onClick = { onAction(HomeAction.SilentGroundingClicked) },
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(vertical = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.feature_home_silent_grounding),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(R.string.feature_home_silent_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            TextButton(
                onClick = { onAction(HomeAction.OpenSupportClicked) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(
                    text = stringResource(R.string.feature_home_open_support),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun ProfileSelectorRow(
    selectedProfile: GroundingProfile,
    onSelect: (GroundingProfile) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = stringResource(R.string.feature_home_profile_label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(GroundingProfile.entries, key = { it.name }) { profile ->
                FilterChip(
                    selected = profile == selectedProfile,
                    onClick = { onSelect(profile) },
                    label = {
                        Text(
                            text = stringResource(profile.displayNameRes()),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Text(
            text = stringResource(selectedProfile.descriptionRes()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f),
        )
    }
}

@Composable
private fun StatusSummaryCard(
    audioRoute: AudioRoute,
    monitoringArmed: Boolean,
    silentFallbackEnabled: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.feature_home_route_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                Text(
                    text = stringResource(routeDescriptionRes(audioRoute)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (silentFallbackEnabled) {
                    Text(
                        text = stringResource(R.string.feature_home_silent_fallback_active),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.feature_home_guardian_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                )
                Text(
                    text =
                        stringResource(
                            if (monitoringArmed) {
                                R.string.feature_home_guardian_active
                            } else {
                                R.string.feature_home_guardian_manual
                            },
                        ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun BlockedNoticeCard(
    reason: BlockReason,
    onStartSilent: () -> Unit,
    onDismiss: () -> Unit,
) {
    val messageRes =
        when (reason) {
            BlockReason.UNSAFE_ROUTE -> R.string.feature_home_blocked_route
            BlockReason.ACTIVE_CALL -> R.string.feature_home_blocked_call
            else -> R.string.feature_home_blocked_generic
        }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(messageRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.feature_home_dismiss))
                }
                OutlinedButton(
                    onClick = onStartSilent,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.feature_home_silent_grounding))
                }
            }
        }
    }
}

private fun routeDescriptionRes(route: AudioRoute): Int =
    when (route) {
        AudioRoute.WIRED_HEADPHONES -> R.string.feature_home_route_wired
        AudioRoute.BLUETOOTH_HEADPHONES -> R.string.feature_home_route_bluetooth
        AudioRoute.BUILT_IN_SPEAKER -> R.string.feature_home_route_speaker
        AudioRoute.SHARED_OR_UNKNOWN -> R.string.feature_home_route_unknown
        AudioRoute.NONE -> R.string.feature_home_route_none
    }

@Preview
@Composable
private fun HomeScreenPreview() {
    GroundingTheme {
        HomeScreen(
            uiState =
                HomeUiState(
                    audioRoute = AudioRoute.WIRED_HEADPHONES,
                    selectedProfile = GroundingProfile.GENTLE,
                ),
            onAction = {},
        )
    }
}

@Preview
@Composable
private fun HomeScreenBlockedPreview() {
    GroundingTheme {
        HomeScreen(
            uiState =
                HomeUiState(
                    audioRoute = AudioRoute.BUILT_IN_SPEAKER,
                    blockedReason = BlockReason.UNSAFE_ROUTE,
                ),
            onAction = {},
        )
    }
}
