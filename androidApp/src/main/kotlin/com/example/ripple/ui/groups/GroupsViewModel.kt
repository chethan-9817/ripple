package com.example.ripple.ui.groups

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ConversationRepository
import com.example.ripple.domain.ChatActions
import com.example.ripple.model.ConversationType
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class GroupsViewModel(
    conversations: ConversationRepository,
    private val chat: ChatActions,
) : ViewModel() {
    val state: StateFlow<GroupsUiState> = conversations.conversations.map { all ->
        GroupsUiState(loading = false, groups = all.filter { it.type == ConversationType.GROUP })
    }.stateFor(this, GroupsUiState())

    fun onAction(action: GroupsAction) {
        when (action) {
            is GroupsAction.DeleteConversation ->
                viewModelScope.launch { chat.deleteConversation(action.conversationId) }
        }
    }
}
