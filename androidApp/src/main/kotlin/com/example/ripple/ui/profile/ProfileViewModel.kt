package com.example.ripple.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ProfileRepository
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.ContactCode
import com.example.ripple.domain.Enrollment
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ProfileViewModel(
    profile: ProfileRepository,
    enrollment: Enrollment,
    private val actions: ContactActions,
) : ViewModel() {
    val state: StateFlow<ProfileUiState> = combine(profile.user, enrollment.certificate) { user, certificate ->
        ProfileUiState(
            peerId = user?.peerId,
            displayName = user?.displayName.orEmpty(),
            qrText = user?.let { ContactCode.encode(it.peerId) }.orEmpty(),
            certificate = certificate,
        )
    }.stateFor(this, ProfileUiState())

    fun onAction(action: ProfileAction) {
        when (action) {
            is ProfileAction.SaveName -> viewModelScope.launch { actions.setOwnName(action.name) }
        }
    }
}
