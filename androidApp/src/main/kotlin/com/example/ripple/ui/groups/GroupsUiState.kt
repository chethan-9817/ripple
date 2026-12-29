package com.example.ripple.ui.groups

import com.example.ripple.model.Conversation

data class GroupsUiState(
    val loading: Boolean = true,
    val groups: List<Conversation> = emptyList(),
)

sealed interface GroupsAction {
    data class DeleteConversation(val conversationId: String) : GroupsAction
}
