package com.example.ripple.ui.home

import androidx.lifecycle.ViewModel
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.ConversationRepository
import com.example.ripple.domain.Enrollment
import com.example.ripple.domain.MeshController
import com.example.ripple.domain.OpenChatRequests
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.model.Conversation
import com.example.ripple.model.ConversationType
import com.example.ripple.model.Reachability
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

class HomeViewModel(
    conversations: ConversationRepository,
    contacts: ContactRepository,
    directory: PeerDirectory,
    mesh: MeshController,
    enrollment: Enrollment,
    private val openChats: OpenChatRequests,
) : ViewModel() {
    private val header: Flow<NetworkHeader> =
        combine(directory.aiReachable, directory.nearby) { aiReachable, peers ->
            when {
                aiReachable -> NetworkHeader.AI_REACHABLE
                peers.any { it.reachability != Reachability.UNKNOWN } -> NetworkHeader.MESH
                else -> NetworkHeader.NO_ONE_IN_RANGE
            }
        }

    private val counts: Flow<HomeUiState> =
        combine(conversations.conversations, contacts.requests) { chats, requests ->
            HomeUiState(
                unreadChats = chats.unread(ConversationType.PERSONAL),
                unreadGroups = chats.unread(ConversationType.GROUP),
                unreadAi = chats.unread(ConversationType.AI),
                requestCount = requests.size,
            )
        }

    val state: StateFlow<HomeUiState> = combine(
        counts, header, mesh.banner, enrollment.certificate, openChats.conversationId,
    ) { counts, header, banner, certificate, openChat ->
        counts.copy(
            header = header,
            banner = banner,
            certificate = certificate,
            openConversationId = openChat,
        )
    }.stateFor(this, HomeUiState())

    fun onAction(action: HomeAction) {
        when (action) {
            HomeAction.ChatOpened -> openChats.handled()
        }
    }

    private fun List<Conversation>.unread(type: ConversationType): Int =
        filter { it.type == type }.sumOf { it.unreadCount }
}
