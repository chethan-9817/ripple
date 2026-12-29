package com.example.ripple.ui.peer

import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability

data class PeerDetailsUiState(
    val peerId: PeerId? = null,
    val name: String = "",
    val isContact: Boolean = false,
    val isRequest: Boolean = false,
    val verified: Boolean = false,
    val blocked: Boolean = false,
    val showKeyWarning: Boolean = false,
    val reachability: Reachability = Reachability.UNKNOWN,
    val hops: Int? = null,
    val lastSeen: Long? = null,
    /** Set after StartChat. Open this chat, then send ChatOpened. */
    val openConversationId: String? = null,
)

sealed interface PeerDetailsAction {
    data object StartChat : PeerDetailsAction
    data object ChatOpened : PeerDetailsAction
    data object AddContact : PeerDetailsAction
    data class Rename(val name: String) : PeerDetailsAction
    data class SetBlocked(val blocked: Boolean) : PeerDetailsAction
    data object DeleteContact : PeerDetailsAction
    data object DismissKeyWarning : PeerDetailsAction
}
