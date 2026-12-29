package com.example.ripple.data

import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.domain.AppClock
import com.example.ripple.domain.IdGenerator
import com.example.ripple.domain.Payload
import com.example.ripple.model.Conversation
import com.example.ripple.model.Group
import com.example.ripple.model.GroupState
import com.example.ripple.model.MessageLimits
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId

/** A saved group change and the peers who now have an envelope waiting. */
data class GroupChange(val groupId: String, val notify: Set<PeerId>)

/** Saves group changes together with the envelopes that announce them. */
class GroupStore(
    private val db: LocalDb,
    private val clock: AppClock,
    private val ids: IdGenerator,
) {
    /** We become the admin. Returns null if the name or the members are not usable. */
    suspend fun create(name: String, others: List<PeerId>): GroupChange? = db.transaction {
        val me = myPeerId() ?: return@transaction null
        val group = Group(
            id = ids.newId(),
            name = name.trim(),
            adminId = me,
            version = 1,
            state = GroupState.ACTIVE,
            members = (listOf(me) + others).distinct(),
        )
        if (!isValid(group) || group.members.size < 2) return@transaction null
        store(group)
        val notify = group.members.toSet() - me
        queueUpdate(group, notify)
        GroupChange(group.id, notify)
    }

    suspend fun rename(groupId: String, name: String): GroupChange? =
        changeAsAdmin(groupId) { it.copy(name = name.trim()) }

    suspend fun addMember(groupId: String, peerId: PeerId): GroupChange? =
        changeAsAdmin(groupId) { if (peerId in it.members) null else it.copy(members = it.members + peerId) }

    suspend fun removeMember(groupId: String, peerId: PeerId): GroupChange? =
        changeAsAdmin(groupId) { group ->
            // The admin leaves with leave() instead, so someone takes over.
            if (peerId !in group.members || peerId == group.adminId) {
                null
            } else {
                group.copy(members = group.members - peerId)
            }
        }

    /** A member asks the admin to be removed. An admin first hands over to the next member. */
    suspend fun leave(groupId: String): GroupChange? = db.transaction {
        val me = myPeerId() ?: return@transaction null
        val group = findGroup(groupId)?.takeIf { it.state == GroupState.ACTIVE } ?: return@transaction null
        val others = group.members - me
        when {
            others.isEmpty() -> {
                groupsQueries.setState(GroupState.REMOVED.name, groupId)
                GroupChange(groupId, emptySet())
            }
            group.adminId == me -> {
                val handedOver = group.copy(
                    adminId = others.first(),
                    members = others,
                    version = group.version + 1,
                    state = GroupState.REMOVED,
                )
                store(handedOver)
                queueUpdate(handedOver, others.toSet())
                GroupChange(groupId, others.toSet())
            }
            else -> {
                groupsQueries.setState(GroupState.LEAVING.name, groupId)
                queueLeave(groupId, group.adminId)
                GroupChange(groupId, setOf(group.adminId))
            }
        }
    }

    suspend fun applyUpdate(sourceId: PeerId, envelopeId: String, update: Payload.GroupUpdate): IncomingResult =
        db.transaction {
            val me = myPeerId() ?: return@transaction IncomingResult.Refused
            val known = findGroup(update.groupId)
            val inGroup = known != null && known.state != GroupState.REMOVED
            val allowed = if (inGroup) {
                sourceId == known?.adminId
            } else {
                sourceId == update.adminId && me in update.members
            }
            val old = known != null && update.version <= known.version
            if (old && sourceId == known?.adminId) {
                // A repeat or an overtaken update. Accept it so the sender stops sending it.
                receivedEnvelopeQueries.insertRow(sourceId.value, envelopeId, clock.now())
                return@transaction IncomingResult.Accepted()
            }
            if (!allowed || old) return@transaction IncomingResult.Refused

            val stillMember = me in update.members
            val leaving = known?.state == GroupState.LEAVING && stillMember
            val group = Group(
                id = update.groupId,
                name = update.name.trim(),
                adminId = update.adminId,
                version = update.version,
                state = when {
                    leaving -> GroupState.LEAVING
                    stillMember -> GroupState.ACTIVE
                    else -> GroupState.REMOVED
                },
                members = update.members,
            )
            if (!isValid(group)) return@transaction IncomingResult.Refused

            receivedEnvelopeQueries.insertRow(sourceId.value, envelopeId, clock.now())
            store(group)
            if (leaving && known?.adminId != group.adminId && group.adminId != me) {
                // The admin changed before our request was handled, so ask the new one.
                queueLeave(group.id, group.adminId)
                IncomingResult.Accepted(notify = setOf(group.adminId))
            } else {
                IncomingResult.Accepted()
            }
        }

    /** [sourceId] can only take themselves out, and only the admin acts on it. */
    suspend fun applyLeave(sourceId: PeerId, envelopeId: String, leave: Payload.GroupLeave): IncomingResult =
        db.transaction {
            val me = myPeerId()
            val group = findGroup(leave.groupId)
            if (me == null || group == null || group.adminId != me || group.state != GroupState.ACTIVE) {
                return@transaction IncomingResult.Refused
            }
            receivedEnvelopeQueries.insertRow(sourceId.value, envelopeId, clock.now())
            if (sourceId !in group.members) return@transaction IncomingResult.Accepted()
            val changed = group.copy(members = group.members - sourceId, version = group.version + 1)
            store(changed)
            val notify = group.members.toSet() - me
            queueUpdate(changed, notify)
            IncomingResult.Accepted(notify = notify)
        }

    private suspend fun changeAsAdmin(groupId: String, change: (Group) -> Group?): GroupChange? = db.transaction {
        val me = myPeerId()
        val group = findGroup(groupId)
        if (me == null || group == null || group.adminId != me || group.state != GroupState.ACTIVE) {
            return@transaction null
        }
        val changed = change(group)?.copy(version = group.version + 1)
        if (changed == null || !isValid(changed)) return@transaction null
        store(changed)
        // A removed member is told too, so their app knows.
        val notify = (group.members + changed.members).toSet() - me
        queueUpdate(changed, notify)
        GroupChange(groupId, notify)
    }

    private fun isValid(group: Group): Boolean =
        group.name.isNotBlank() &&
            group.name.length <= MessageLimits.MAX_NAME_LENGTH &&
            group.adminId in group.members &&
            group.members.size <= MessageLimits.MAX_GROUP_MEMBERS &&
            group.members.distinct().size == group.members.size

    private fun RippleDatabase.store(group: Group) {
        val before = findGroup(group.id)?.members.orEmpty()
        saveGroup(group)
        group.members.forEach { contactQueries.ensure(it.value) }
        ensureGroupConversation(group.id)
        (before - group.members.toSet()).forEach { stopSendingTo(group.id, it) }
    }

    /** Messages a removed member never got must not reach them, or hold back the status. */
    private fun RippleDatabase.stopSendingTo(groupId: String, peerId: PeerId) {
        val me = myPeerId() ?: return
        deliveryQueries.forConversationAndPeer(Conversation.groupId(groupId), peerId.value).executeAsList()
            .filterNot { it.status == MessageStatus.DELIVERED.name || it.status == MessageStatus.READ.name }
            .forEach { row ->
                deliveryQueries.deleteEnvelope(row.envelopeId)
                val messageId = row.messageId ?: return@forEach
                if (deliveryQueries.forMessage(messageId).executeAsList().isEmpty()) {
                    messageQueries.setStatus(MessageStatus.SENT.name, me.value, messageId)
                } else {
                    refreshStatus(me, messageId)
                }
            }
    }

    private fun RippleDatabase.queueUpdate(group: Group, peers: Set<PeerId>) {
        val payload = Payload.GroupUpdate(group.id, group.name, group.adminId, group.members, group.version)
        peers.forEach { peer ->
            // The newest update replaces any that is still waiting.
            deliveryQueries.deleteControl(OutgoingKind.GROUP_UPDATE.name, group.id, peer.value)
            queueControl(peer, OutgoingKind.GROUP_UPDATE, group.id, payload, ids, clock.now())
        }
    }

    private fun RippleDatabase.queueLeave(groupId: String, adminId: PeerId) {
        deliveryQueries.deleteControl(OutgoingKind.GROUP_LEAVE.name, groupId, adminId.value)
        queueControl(adminId, OutgoingKind.GROUP_LEAVE, groupId, Payload.GroupLeave(groupId), ids, clock.now())
    }
}
