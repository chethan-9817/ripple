package com.example.ripple.ui.groupcreate

import com.example.ripple.model.Contact
import com.example.ripple.model.PeerId

data class CreateGroupUiState(
    val name: String = "",
    val contacts: List<Contact> = emptyList(),
    val selected: Set<PeerId> = emptySet(),
    val creating: Boolean = false,
    /** Set once the group exists. Open this chat, then send Opened. */
    val createdConversationId: String? = null,
) {
    val canCreate: Boolean get() = name.isNotBlank() && selected.isNotEmpty() && !creating
}

sealed interface CreateGroupAction {
    data class NameChanged(val name: String) : CreateGroupAction
    data class ToggleMember(val peerId: PeerId) : CreateGroupAction
    data object Create : CreateGroupAction
    data object Opened : CreateGroupAction
}
