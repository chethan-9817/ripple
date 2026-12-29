package com.example.ripple.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.SettingsRepository
import com.example.ripple.domain.WipeData
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settings: SettingsRepository,
    private val wipeData: WipeData,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val local = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = combine(local, settings.settings) { current, saved ->
        current.copy(settings = saved)
    }.stateFor(this, SettingsUiState())

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SetTheme -> viewModelScope.launch { settings.setTheme(action.theme) }
            is SettingsAction.SetReadReceipts -> viewModelScope.launch { settings.setReadReceipts(action.enabled) }
            is SettingsAction.SetHideNotificationText ->
                viewModelScope.launch { settings.setHideNotificationText(action.hidden) }
            SettingsAction.AskToWipe -> local.update { it.copy(confirmingWipe = true) }
            SettingsAction.CancelWipe -> local.update { it.copy(confirmingWipe = false) }
            SettingsAction.ConfirmWipe -> wipe()
        }
    }

    private fun wipe() {
        if (!local.value.confirmingWipe || local.value.wiping) return
        local.update { it.copy(confirmingWipe = false, wiping = true) }
        // This screen closes during the wipe, which must still finish.
        appScope.launch {
            wipeData.wipe()
            local.update { it.copy(wiping = false) }
        }
    }
}
