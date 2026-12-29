package com.example.ripple.ui.chats

import com.example.ripple.model.Conversation

data class ChatsUiState(
    val loading: Boolean = true,
    val query: String = "",
    val conversations: List<Conversation> = emptyList(),
    val requestCount: Int = 0,
)

sealed interface ChatsAction {
    data class QueryChanged(val query: String) : ChatsAction
    data class DeleteConversation(val conversationId: String) : ChatsAction
}
