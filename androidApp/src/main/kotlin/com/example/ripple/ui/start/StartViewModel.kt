package com.example.ripple.ui.start

import androidx.lifecycle.ViewModel
import com.example.ripple.data.ProfileRepository
import com.example.ripple.data.SettingsRepository
import com.example.ripple.domain.PermissionMonitor
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

class StartViewModel(
    profile: ProfileRepository,
    settings: SettingsRepository,
    permissions: PermissionMonitor,
) : ViewModel() {
    val state: StateFlow<StartUiState> =
        combine(profile.user, settings.settings, permissions.items) { user, saved, items ->
            StartUiState(
                when {
                    user == null -> StartStep.SIGN_IN
                    user.displayName.isBlank() -> StartStep.NAME
                    !saved.permissionsAsked && items.any { !it.granted } -> StartStep.PERMISSIONS
                    else -> StartStep.HOME
                },
            )
        }.stateFor(this, StartUiState())
}
