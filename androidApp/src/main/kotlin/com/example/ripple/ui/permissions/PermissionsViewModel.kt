package com.example.ripple.ui.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.SettingsRepository
import com.example.ripple.domain.PermissionMonitor
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PermissionsViewModel(
    private val permissions: PermissionMonitor,
    private val settings: SettingsRepository,
) : ViewModel() {
    val state: StateFlow<PermissionsUiState> =
        permissions.items.map { PermissionsUiState(it) }.stateFor(this, PermissionsUiState(permissions.items.value))

    fun onAction(action: PermissionsAction) {
        when (action) {
            PermissionsAction.Refresh -> permissions.refresh()
            PermissionsAction.Continue -> viewModelScope.launch { settings.setPermissionsAsked() }
        }
    }
}
