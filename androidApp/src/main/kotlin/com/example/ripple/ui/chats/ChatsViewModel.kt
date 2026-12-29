package com.example.ripple.ui.chats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.ConversationRepository
import com.example.ripple.domain.ChatActions
import com.example.ripple.model.ConversationType
import com.example.ripple.model.RequestState
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class ChatsViewModel(
    conversations: ConversationRepository,
    contacts: ContactRepository,
    private val chat: ChatActions,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val state: StateFlow<ChatsUiState> =
        combine(conversations.conversations, contacts.known, query) { all, known, text ->
            // Requests have their own screen.
            val requests = known.filter { it.requestState == RequestState.PENDING }
            val requestIds = requests.map { it.peerId.value }.toSet()
            ChatsUiState(
                loading = false,
                query = text,
                conversations = all.filter {
                    it.type == ConversationType.PERSONAL &&
                        it.targetId !in requestIds &&
                        (it.lastMessage != null || it.draft.isNotBlank()) &&
                        it.title.contains(text.trim(), ignoreCase = true)
                },
                requestCount = requests.count { !it.blocked },
            )
        }.stateFor(this, ChatsUiState())

    fun onAction(action: ChatsAction) {
        when (action) {
            is ChatsAction.QueryChanged -> query.value = action.query
            is ChatsAction.DeleteConversation ->
                viewModelScope.launch { chat.deleteConversation(action.conversationId) }
        }
    }
}
