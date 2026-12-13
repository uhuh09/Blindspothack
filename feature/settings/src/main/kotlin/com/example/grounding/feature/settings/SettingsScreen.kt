package com.example.grounding.feature.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.example.grounding.core.model.UserPreferences
import java.io.IOException
import java.nio.charset.StandardCharsets
import kotlin.math.roundToInt

/** Stateful entry point: wires [SettingsViewModel] and explicit local document export. */
@Composable
fun SettingsRoute(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exportFilename = stringResource(R.string.feature_settings_export_filename)

    val exportLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            val payload = uiState.pendingExportJson
            if (uri == null || payload == null) {
                viewModel.onAction(SettingsAction.ExportCancelled)
            } else {
                val success = writeExportToUri(context, uri, payload)
                viewModel.onAction(SettingsAction.ExportCompleted(success))
            }
        }

    LaunchedEffect(uiState.pendingExportJson) {
        if (uiState.pendingExportJson != null) {
            exportLauncher.launch(exportFilename)
        }
    }

    SettingsScreen(
        uiState = uiState,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@Composable
fun AudioGainPreviewScreen(onStop: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.feature_settings_gain_preview_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            OutlinedButton(onClick = onStop, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.feature_settings_gain_preview_stop))
            }
        }
    }
}

/**
 * Profiles, audio gain, silent haptic fallback, automation status, local history controls,
 * explicit export, full local deletion, and consent withdrawal.
 */
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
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
                    .padding(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.feature_settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = stringResource(R.string.feature_settings_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
                )
            }

            uiState.statusBanner?.let { banner ->
                StatusBannerCard(
                    banner = banner,
                    onDismiss = { onAction(SettingsAction.DismissBannerClicked) },
                )
            }

            SectionHeading(stringResource(R.string.feature_settings_section_profiles))
            ProfilePickerCard(
                selectedProfile = uiState.defaultProfile,
                onSelect = { onAction(SettingsAction.DefaultProfileSelected(it)) },
            )

            SectionHeading(stringResource(R.string.feature_settings_section_audio_safety))
            AudioAndSafetyCard(
                gain = uiState.draftAudioGain ?: uiState.initialAudioGain,
                hasDraftGain = uiState.draftAudioGain != null,
                canSaveGain = uiState.canSaveAudioGain,
                gainBusy = uiState.isAudioGainBusy,
                silentFallbackEnabled = uiState.silentFallbackEnabled,
                onGainChanged = { onAction(SettingsAction.InitialAudioGainChanged(it)) },
                onPreviewGain = { onAction(SettingsAction.PreviewAudioGainClicked) },
                onSaveGain = { onAction(SettingsAction.SaveAudioGainClicked) },
                onSilentFallbackToggled = { onAction(SettingsAction.SilentFallbackToggled(it)) },
            )

            SectionHeading(stringResource(R.string.feature_settings_section_automation))
            AutomationStatusCard()

            SectionHeading(stringResource(R.string.feature_settings_section_privacy))
            PrivacyAndDataCard(
                historyEnabled = uiState.historyEnabled,
                onHistoryToggled = { onAction(SettingsAction.HistoryEnabledToggled(it)) },
                onExportClicked = { onAction(SettingsAction.ExportHistoryClicked) },
                onDeleteClicked = { onAction(SettingsAction.RequestDeleteAllDataClicked) },
                onWithdrawClicked = { onAction(SettingsAction.RequestWithdrawConsentClicked) },
            )
        }
    }

    when (uiState.activeDialog) {
        SettingsConfirmationDialog.DELETE_ALL_DATA ->
            ConfirmationDialog(
                title = stringResource(R.string.feature_settings_delete_dialog_title),
                body = stringResource(R.string.feature_settings_delete_dialog_body),
                confirmLabel = stringResource(R.string.feature_settings_delete_confirm),
                onConfirm = { onAction(SettingsAction.ConfirmDeleteAllDataClicked) },
                onDismiss = { onAction(SettingsAction.DismissDialogClicked) },
            )

        SettingsConfirmationDialog.WITHDRAW_CONSENT ->
            ConfirmationDialog(
                title = stringResource(R.string.feature_settings_withdraw_dialog_title),
                body = stringResource(R.string.feature_settings_withdraw_dialog_body),
                confirmLabel = stringResource(R.string.feature_settings_withdraw_confirm),
                onConfirm = { onAction(SettingsAction.ConfirmWithdrawConsentClicked) },
                onDismiss = { onAction(SettingsAction.DismissDialogClicked) },
            )

        null -> Unit
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun StatusBannerCard(
    banner: SettingsStatusBanner,
    onDismiss: () -> Unit,
) {
    val textRes =
        when (banner) {
            SettingsStatusBanner.DATA_DELETED -> R.string.feature_settings_status_deleted
            SettingsStatusBanner.DELETE_FAILED -> R.string.feature_settings_status_delete_failed
            SettingsStatusBanner.GAIN_PREVIEW_FAILED -> R.string.feature_settings_status_gain_preview_failed
            SettingsStatusBanner.GAIN_SAVE_FAILED -> R.string.feature_settings_status_gain_save_failed
            SettingsStatusBanner.CONSENT_WITHDRAWN -> R.string.feature_settings_status_withdrawn
            SettingsStatusBanner.HISTORY_EXPORTED -> R.string.feature_settings_status_exported
            SettingsStatusBanner.EXPORT_FAILED -> R.string.feature_settings_status_export_failed
        }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(textRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.feature_settings_dismiss))
            }
        }
    }
}

@Composable
private fun ProfilePickerCard(
    selectedProfile: GroundingProfile,
    onSelect: (GroundingProfile) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.feature_settings_profiles_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                modifier = Modifier.padding(bottom = 8.dp),
            )
            GroundingProfile.entries.forEach { profile ->
                val selected = profile == selectedProfile
                val title =
                    stringResource(
                        R.string.feature_settings_profile_row_format,
                        stringResource(profile.displayNameRes()),
                        stringResource(profile.durationLabelRes()),
                    )
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(
                                selected = selected,
                                onClick = { onSelect(profile) },
                                role = Role.RadioButton,
                            )
                            .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    RadioButton(selected = selected, onClick = null)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(profile.descriptionRes()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioAndSafetyCard(
    gain: Float,
    hasDraftGain: Boolean,
    canSaveGain: Boolean,
    gainBusy: Boolean,
    silentFallbackEnabled: Boolean,
    onGainChanged: (Float) -> Unit,
    onPreviewGain: () -> Unit,
    onSaveGain: () -> Unit,
    onSilentFallbackToggled: (Boolean) -> Unit,
) {
    val percent = (gain * 100f).roundToInt()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.feature_settings_gain_label_format, percent),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.feature_settings_gain_caption),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                )
                Slider(
                    value = gain,
                    onValueChange = onGainChanged,
                    enabled = !gainBusy,
                    valueRange = UserPreferences.MIN_AUDIO_GAIN..UserPreferences.MAX_AUDIO_GAIN,
                    steps = 8,
                )
                if (hasDraftGain) {
                    OutlinedButton(
                        onClick = onPreviewGain,
                        enabled = !gainBusy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.feature_settings_gain_preview_button))
                    }
                    OutlinedButton(
                        onClick = onSaveGain,
                        enabled = canSaveGain,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.feature_settings_gain_save_button))
                    }
                }
            }

            ToggleRow(
                title = stringResource(R.string.feature_settings_silent_fallback_title),
                caption = stringResource(R.string.feature_settings_silent_fallback_caption),
                checked = silentFallbackEnabled,
                onCheckedChange = onSilentFallbackToggled,
            )
        }
    }
}

@Composable
private fun AutomationStatusCard() {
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
                text = stringResource(R.string.feature_settings_automation_manual_title),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.feature_settings_automation_manual_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun PrivacyAndDataCard(
    historyEnabled: Boolean,
    onHistoryToggled: (Boolean) -> Unit,
    onExportClicked: () -> Unit,
    onDeleteClicked: () -> Unit,
    onWithdrawClicked: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ToggleRow(
                title = stringResource(R.string.feature_settings_history_toggle_title),
                caption = stringResource(R.string.feature_settings_history_toggle_caption),
                checked = historyEnabled,
                onCheckedChange = onHistoryToggled,
            )
            OutlinedButton(
                onClick = onExportClicked,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(stringResource(R.string.feature_settings_export_button))
            }
            OutlinedButton(
                onClick = onDeleteClicked,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            ) {
                Text(stringResource(R.string.feature_settings_delete_button))
            }
            TextButton(
                onClick = onWithdrawClicked,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.feature_settings_withdraw_button))
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    caption: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ConfirmationDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.feature_settings_cancel))
            }
        },
    )
}

private fun writeExportToUri(
    context: Context,
    uri: Uri,
    json: String,
): Boolean =
    try {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(json.toByteArray(StandardCharsets.UTF_8))
            stream.flush()
            true
        } ?: false
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

@Preview
@Composable
private fun SettingsScreenPreview() {
    GroundingTheme {
        SettingsScreen(
            uiState =
                SettingsUiState(
                    defaultProfile = GroundingProfile.GENTLE,
                    silentFallbackEnabled = true,
                ),
            onAction = {},
        )
    }
}
