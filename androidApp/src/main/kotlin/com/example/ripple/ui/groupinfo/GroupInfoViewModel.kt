package com.example.ripple.ui.groupinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.GroupRepository
import com.example.ripple.data.ProfileRepository
import com.example.ripple.domain.GroupActions
import com.example.ripple.model.GroupState
import com.example.ripple.model.RequestState
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class GroupInfoViewModel(
    private val groupId: String,
    groups: GroupRepository,
    contacts: ContactRepository,
    profile: ProfileRepository,
    private val actions: GroupActions,
) : ViewModel() {
    private val failed = MutableStateFlow(false)

    val state: StateFlow<GroupInfoUiState> =
        combine(groups.observe(groupId), contacts.known, profile.user, failed) { group, known, me, changeFailed ->
            if (group == null) return@combine GroupInfoUiState(groupId)
            val names = known.associate { it.peerId to it.displayName }
            val active = group.state == GroupState.ACTIVE
            GroupInfoUiState(
                groupId = groupId,
                name = group.name,
                members = group.members.map { id ->
                    val isMe = id == me?.peerId
                    GroupMember(
                        peerId = id,
                        name = if (isMe) me?.displayName.orEmpty() else names[id] ?: id.shortId(),
                        isAdmin = id == group.adminId,
                        isMe = isMe,
                    )
                },
                candidates = known.filter {
                    it.requestState == RequestState.ACCEPTED && !it.blocked && it.peerId !in group.members
                },
                isAdmin = active && group.adminId == me?.peerId,
                isMember = active,
                changeFailed = changeFailed,
            )
        }.stateFor(this, GroupInfoUiState(groupId))

    fun onAction(action: GroupInfoAction) {
        when (action) {
            is GroupInfoAction.Rename -> change { actions.rename(groupId, action.name) }
            is GroupInfoAction.AddMember -> change { actions.addMember(groupId, action.peerId) }
            is GroupInfoAction.RemoveMember -> change { actions.removeMember(groupId, action.peerId) }
            GroupInfoAction.Leave -> change { actions.leave(groupId) }
            GroupInfoAction.DismissError -> failed.value = false
        }
    }

    private fun change(block: suspend () -> Boolean) {
        viewModelScope.launch { failed.value = !block() }
    }
}
