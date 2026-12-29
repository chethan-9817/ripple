package com.example.ripple.ui.peer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.ConversationRepository
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class PeerDetailsViewModel(
    private val peerId: PeerId,
    directory: PeerDirectory,
    contacts: ContactRepository,
    private val conversations: ConversationRepository,
    private val actions: ContactActions,
) : ViewModel() {
    private val openChat = MutableStateFlow<String?>(null)

    val state: StateFlow<PeerDetailsUiState> =
        combine(directory.observe(peerId), contacts.observe(peerId), openChat) { peer, contact, chat ->
            PeerDetailsUiState(
                peerId = peerId,
                name = peer.name,
                isContact = peer.isContact,
                isRequest = contact?.requestState == RequestState.PENDING,
                verified = peer.verified,
                blocked = peer.blocked,
                showKeyWarning = contact?.previousPeerId != null,
                reachability = peer.reachability,
                hops = peer.hops,
                lastSeen = peer.lastSeen,
                openConversationId = chat,
            )
        }.stateFor(this, PeerDetailsUiState(peerId = peerId, name = peerId.shortId()))

    fun onAction(action: PeerDetailsAction) {
        viewModelScope.launch {
            when (action) {
                PeerDetailsAction.StartChat -> openChat.value = conversations.openPersonal(peerId)
                PeerDetailsAction.ChatOpened -> openChat.value = null
                PeerDetailsAction.AddContact -> actions.add(peerId)
                is PeerDetailsAction.Rename -> actions.rename(peerId, action.name)
                is PeerDetailsAction.SetBlocked -> actions.setBlocked(peerId, action.blocked)
                PeerDetailsAction.DeleteContact -> actions.delete(peerId)
                PeerDetailsAction.DismissKeyWarning -> actions.dismissKeyWarning(peerId)
            }
        }
    }
}
