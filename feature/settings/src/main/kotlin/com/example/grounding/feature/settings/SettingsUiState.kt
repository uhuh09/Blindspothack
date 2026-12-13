package com.example.grounding.feature.settings

import com.example.grounding.core.model.AutomationLevel
import com.example.grounding.core.model.GroundingProfile
import com.example.grounding.core.model.UserPreferences

enum class SettingsConfirmationDialog {
    DELETE_ALL_DATA,
    WITHDRAW_CONSENT,
}

enum class SettingsStatusBanner {
    DATA_DELETED,
    DELETE_FAILED,
    GAIN_PREVIEW_FAILED,
    GAIN_SAVE_FAILED,
    CONSENT_WITHDRAWN,
    HISTORY_EXPORTED,
    EXPORT_FAILED,
}

/** Everything the Settings screen renders. Immutable; produced only by [SettingsViewModel]. */
data class SettingsUiState(
    val defaultProfile: GroundingProfile = GroundingProfile.STANDARD,
    val automationLevel: AutomationLevel = AutomationLevel.MANUAL_ONLY,
    val silentFallbackEnabled: Boolean = false,
    val initialAudioGain: Float = UserPreferences.PROVISIONAL_INITIAL_AUDIO_GAIN,
    val draftAudioGain: Float? = null,
    val canSaveAudioGain: Boolean = false,
    val isAudioGainBusy: Boolean = false,
    val historyEnabled: Boolean = true,
    val activeDialog: SettingsConfirmationDialog? = null,
    val statusBanner: SettingsStatusBanner? = null,
    /** Non-null only while a user-initiated JSON export document is ready to write. */
    val pendingExportJson: String? = null,
)

/** Everything the user can do on Settings. */
sealed interface SettingsAction {
    data class DefaultProfileSelected(val profile: GroundingProfile) : SettingsAction

    data class InitialAudioGainChanged(val gain: Float) : SettingsAction

    data object PreviewAudioGainClicked : SettingsAction

    data object SaveAudioGainClicked : SettingsAction

    data class SilentFallbackToggled(val enabled: Boolean) : SettingsAction

    data class HistoryEnabledToggled(val enabled: Boolean) : SettingsAction

    data object ExportHistoryClicked : SettingsAction

    data class ExportCompleted(val success: Boolean) : SettingsAction

    data object ExportCancelled : SettingsAction

    data object RequestDeleteAllDataClicked : SettingsAction

    data object ConfirmDeleteAllDataClicked : SettingsAction

    data object RequestWithdrawConsentClicked : SettingsAction

    data object ConfirmWithdrawConsentClicked : SettingsAction

    data object DismissDialogClicked : SettingsAction

    data object DismissBannerClicked : SettingsAction
}
