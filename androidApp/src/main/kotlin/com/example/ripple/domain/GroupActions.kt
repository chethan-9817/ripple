package com.example.ripple.domain

import com.example.ripple.data.GroupChange
import com.example.ripple.data.GroupStore
import com.example.ripple.model.PeerId

/** Each change is saved first and then sent to every affected member. */
class GroupActions(
    private val store: GroupStore,
    private val outbox: Outbox,
) {
    /** Returns the new group's ID, or null if it could not be created. */
    suspend fun create(name: String, members: List<PeerId>): String? = announce { store.create(name, members) }

    /** These return false if we are not the admin or the change makes no sense. */
    suspend fun rename(groupId: String, name: String): Boolean = announce { store.rename(groupId, name) } != null

    suspend fun addMember(groupId: String, peerId: PeerId): Boolean =
        announce { store.addMember(groupId, peerId) } != null

    suspend fun removeMember(groupId: String, peerId: PeerId): Boolean =
        announce { store.removeMember(groupId, peerId) } != null

    suspend fun leave(groupId: String): Boolean = announce { store.leave(groupId) } != null

    private suspend fun announce(change: suspend () -> GroupChange?): String? {
        // Paused, so a message to a member being removed cannot be sent at the same moment.
        val saved = outbox.whilePaused(change) ?: return null
        outbox.requestFlush(saved.notify)
        return saved.groupId
    }
}
