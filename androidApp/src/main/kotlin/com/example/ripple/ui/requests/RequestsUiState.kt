package com.example.ripple.ui.requests

import com.example.ripple.model.Contact
import com.example.ripple.model.PeerId

data class RequestsUiState(
    val requests: List<Contact> = emptyList(),
)

sealed interface RequestsAction {
    data class Accept(val peerId: PeerId) : RequestsAction
    data class Block(val peerId: PeerId) : RequestsAction
}
