package com.example.ripple.ui.contacts

import com.example.ripple.model.Contact
import com.example.ripple.model.PeerId

data class ContactsUiState(
    val contacts: List<Contact> = emptyList(),
)

sealed interface ContactsAction {
    data class Rename(val peerId: PeerId, val name: String) : ContactsAction
    data class SetBlocked(val peerId: PeerId, val blocked: Boolean) : ContactsAction
    data class Delete(val peerId: PeerId) : ContactsAction
}
