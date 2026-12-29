package com.example.ripple.ui.groupcreate

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.domain.GroupActions
import com.example.ripple.model.Conversation
import com.example.ripple.model.MessageLimits
import com.example.ripple.model.PeerId
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CreateGroupViewModel(
    contacts: ContactRepository,
    private val groups: GroupActions,
) : ViewModel() {
    private val form = MutableStateFlow(CreateGroupUiState())

    val state: StateFlow<CreateGroupUiState> = combine(form, contacts.contacts) { current, people ->
        current.copy(contacts = people.filterNot { it.blocked })
    }.stateFor(this, CreateGroupUiState())

    fun onAction(action: CreateGroupAction) {
        when (action) {
            is CreateGroupAction.NameChanged ->
                form.update { it.copy(name = action.name.take(MessageLimits.MAX_NAME_LENGTH)) }
            is CreateGroupAction.ToggleMember -> form.update { it.copy(selected = toggle(it.selected, action.peerId)) }
            CreateGroupAction.Create -> create()
            CreateGroupAction.Opened -> form.value = CreateGroupUiState()
        }
    }

    private fun toggle(selected: Set<PeerId>, peerId: PeerId): Set<PeerId> = when {
        peerId in selected -> selected - peerId
        // One place is ours.
        selected.size < MessageLimits.MAX_GROUP_MEMBERS - 1 -> selected + peerId
        else -> selected
    }

    private fun create() {
        val current = form.value
        if (!current.canCreate) return
        form.update { it.copy(creating = true) }
        viewModelScope.launch {
            val groupId = groups.create(current.name, current.selected.toList())
            form.update {
                it.copy(creating = false, createdConversationId = groupId?.let { id -> Conversation.groupId(id) })
            }
        }
    }
}
