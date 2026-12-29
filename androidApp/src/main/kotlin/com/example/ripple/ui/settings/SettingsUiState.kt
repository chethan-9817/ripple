package com.example.ripple.ui.settings

import com.example.ripple.data.Settings
import com.example.ripple.data.ThemeMode

data class SettingsUiState(
    val settings: Settings = Settings(),
    val confirmingWipe: Boolean = false,
    val wiping: Boolean = false,
)

sealed interface SettingsAction {
    data class SetTheme(val theme: ThemeMode) : SettingsAction
    data class SetReadReceipts(val enabled: Boolean) : SettingsAction
    data class SetHideNotificationText(val hidden: Boolean) : SettingsAction
    data object AskToWipe : SettingsAction
    data object CancelWipe : SettingsAction
    data object ConfirmWipe : SettingsAction
}
