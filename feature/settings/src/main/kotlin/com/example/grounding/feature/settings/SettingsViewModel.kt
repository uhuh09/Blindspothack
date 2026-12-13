package com.example.grounding.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grounding.core.common.WallClock
import com.example.grounding.core.database.HistoryExporter
import com.example.grounding.core.database.LocalDataDeletion
import com.example.grounding.core.database.LocalHistoryRepository
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.preferences.UserPreferencesRepository
import com.example.grounding.engine.intervention.InterventionCoordinator
import com.example.grounding.engine.intervention.InterventionEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Manages non-sensitive preferences, explicit local export, full local data deletion,
 * and immediate consent withdrawal (architecture spec §11, §14; docs/safety-and-privacy.md #3, #24, #26).
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val preferencesRepository: UserPreferencesRepository,
        private val historyRepository: LocalHistoryRepository,
        private val coordinator: InterventionCoordinator,
        private val wallClock: WallClock,
        private val localDataDeletion: LocalDataDeletion,
    ) : ViewModel() {
        private data class GainEdit(
            val draft: Float? = null,
            val previewed: Boolean = false,
            val busy: Boolean = false,
        )

        private val activeDialog = MutableStateFlow<SettingsConfirmationDialog?>(null)
        private val statusBanner = MutableStateFlow<SettingsStatusBanner?>(null)
        private val pendingExportJson = MutableStateFlow<String?>(null)
        private val gainEdit = MutableStateFlow(GainEdit())

        val uiState: StateFlow<SettingsUiState> =
            combine(
                preferencesRepository.preferences,
                activeDialog,
                statusBanner,
                pendingExportJson,
                gainEdit,
            ) { prefs, dialog, banner, exportJson, gain ->
                SettingsUiState(
                    defaultProfile = prefs.defaultProfile,
                    automationLevel = prefs.automationLevel,
                    silentFallbackEnabled = prefs.silentFallbackEnabled,
                    initialAudioGain = prefs.initialAudioGain,
                    draftAudioGain = gain.draft,
                    canSaveAudioGain = gain.previewed && !gain.busy,
                    isAudioGainBusy = gain.busy,
                    historyEnabled = prefs.historyEnabled,
                    activeDialog = dialog,
                    statusBanner = banner,
                    pendingExportJson = exportJson,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

        fun onAction(action: SettingsAction) {
            when (action) {
                is SettingsAction.DefaultProfileSelected ->
                    viewModelScope.launch { preferencesRepository.setDefaultProfile(action.profile) }

                is SettingsAction.InitialAudioGainChanged -> {
                    if (!gainEdit.value.busy && gainEdit.value.draft != action.gain) {
                        gainEdit.value = GainEdit(draft = action.gain)
                    }
                }

                SettingsAction.PreviewAudioGainClicked -> previewAudioGain()

                SettingsAction.SaveAudioGainClicked -> saveAudioGain()

                is SettingsAction.SilentFallbackToggled ->
                    viewModelScope.launch { preferencesRepository.setSilentFallbackEnabled(action.enabled) }

                is SettingsAction.HistoryEnabledToggled ->
                    viewModelScope.launch { preferencesRepository.setHistoryEnabled(action.enabled) }

                SettingsAction.ExportHistoryClicked -> {
                    viewModelScope.launch {
                        val history = historyRepository.observeHistory().first()
                        val safetyEvents =
                            historyRepository.observeRecentSafetyEvents(EXPORT_SAFETY_EVENT_LIMIT).first()
                        pendingExportJson.value =
                            HistoryExporter.toJson(
                                exportedAtEpochMs = wallClock.nowEpochMs(),
                                sessions = history.sessions,
                                safetyEvents = safetyEvents,
                            )
                    }
                }

                is SettingsAction.ExportCompleted -> {
                    pendingExportJson.value = null
                    statusBanner.value =
                        if (action.success) {
                            SettingsStatusBanner.HISTORY_EXPORTED
                        } else {
                            SettingsStatusBanner.EXPORT_FAILED
                        }
                }

                SettingsAction.ExportCancelled -> {
                    pendingExportJson.value = null
                }

                SettingsAction.RequestDeleteAllDataClicked -> {
                    activeDialog.value = SettingsConfirmationDialog.DELETE_ALL_DATA
                }

                SettingsAction.ConfirmDeleteAllDataClicked -> {
                    activeDialog.value = null
                    viewModelScope.launch {
                        statusBanner.value =
                            if (localDataDeletion.deleteAllLocalData()) {
                                pendingExportJson.value = null
                                SettingsStatusBanner.DATA_DELETED
                            } else {
                                SettingsStatusBanner.DELETE_FAILED
                            }
                    }
                }

                SettingsAction.RequestWithdrawConsentClicked -> {
                    activeDialog.value = SettingsConfirmationDialog.WITHDRAW_CONSENT
                }

                SettingsAction.ConfirmWithdrawConsentClicked -> {
                    activeDialog.value = null
                    // Stop any monitoring immediately before resetting stored preferences (rule #24).
                    coordinator.dispatch(InterventionEvent.MonitoringDisabled)
                    viewModelScope.launch {
                        preferencesRepository.resetToSafeDefaults()
                        gainEdit.value = GainEdit()
                        statusBanner.value = SettingsStatusBanner.CONSENT_WITHDRAWN
                    }
                }

                SettingsAction.DismissDialogClicked -> {
                    activeDialog.value = null
                }

                SettingsAction.DismissBannerClicked -> {
                    statusBanner.value = null
                }
            }
        }

        private fun previewAudioGain() {
            val edit = gainEdit.value
            val gain = edit.draft ?: return
            if (edit.busy) return
            if (statusBanner.value == SettingsStatusBanner.GAIN_PREVIEW_FAILED) statusBanner.value = null
            gainEdit.value = edit.copy(previewed = false, busy = true)
            val profile = uiState.value.defaultProfile
            coordinator.dispatch(
                InterventionEvent.PreviewAudioGain(
                    gain = gain,
                    profile = if (profile == GroundingProfile.SILENT) GroundingProfile.STANDARD else profile,
                    onFinished = { audible ->
                        gainEdit.value = GainEdit(draft = gain, previewed = audible)
                        if (!audible) statusBanner.value = SettingsStatusBanner.GAIN_PREVIEW_FAILED
                    },
                ),
            )
        }

        private fun saveAudioGain() {
            val edit = gainEdit.value
            val gain = edit.draft ?: return
            if (edit.busy || !edit.previewed) return
            gainEdit.value = edit.copy(busy = true)
            viewModelScope.launch {
                try {
                    preferencesRepository.setInitialAudioGain(gain)
                    gainEdit.value = GainEdit()
                    if (statusBanner.value == SettingsStatusBanner.GAIN_SAVE_FAILED) statusBanner.value = null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    gainEdit.value = edit
                    statusBanner.value = SettingsStatusBanner.GAIN_SAVE_FAILED
                }
            }
        }

        companion object {
            private const val EXPORT_SAFETY_EVENT_LIMIT = 200
        }
    }
