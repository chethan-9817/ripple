package com.example.ripple.ui.groupinfo

import com.example.ripple.model.Contact
import com.example.ripple.model.PeerId

data class GroupMember(
    val peerId: PeerId,
    val name: String,
    val isAdmin: Boolean,
    val isMe: Boolean,
)

data class GroupInfoUiState(
    val groupId: String = "",
    val name: String = "",
    val members: List<GroupMember> = emptyList(),
    /** Contacts who are not in the group yet. */
    val candidates: List<Contact> = emptyList(),
    val isAdmin: Boolean = false,
    val isMember: Boolean = false,
    /** The last change was refused, for example because we are no longer admin. */
    val changeFailed: Boolean = false,
)

sealed interface GroupInfoAction {
    data class Rename(val name: String) : GroupInfoAction
    data class AddMember(val peerId: PeerId) : GroupInfoAction
    data class RemoveMember(val peerId: PeerId) : GroupInfoAction
    data object Leave : GroupInfoAction
    data object DismissError : GroupInfoAction
}
