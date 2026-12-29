package com.example.ripple.ui.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.domain.ContactActions
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ContactsViewModel(
    contacts: ContactRepository,
    private val actions: ContactActions,
) : ViewModel() {
    val state: StateFlow<ContactsUiState> =
        contacts.contacts.map { ContactsUiState(it) }.stateFor(this, ContactsUiState())

    fun onAction(action: ContactsAction) {
        viewModelScope.launch {
            when (action) {
                is ContactsAction.Rename -> actions.rename(action.peerId, action.name)
                is ContactsAction.SetBlocked -> actions.setBlocked(action.peerId, action.blocked)
                is ContactsAction.Delete -> actions.delete(action.peerId)
            }
        }
    }
}
