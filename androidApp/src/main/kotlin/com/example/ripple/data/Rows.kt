package com.example.ripple.data

import com.example.ripple.data.db.Contact as ContactRow
import com.example.ripple.data.db.Group_info as GroupRow
import com.example.ripple.data.db.Message as MessageRow
import com.example.ripple.data.db.Profile as ProfileRow
import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.model.Contact
import com.example.ripple.model.Conversation
import com.example.ripple.model.Group
import com.example.ripple.model.GroupState
import com.example.ripple.model.Message
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.model.User

internal fun Boolean.toLong(): Long = if (this) 1L else 0L

internal fun ProfileRow.toUser() = User(PeerId(peerId), userId, displayName, certificateExpiresAt)

internal fun ContactRow.toContact() = Contact(
    peerId = PeerId(peerId),
    userId = userId,
    profileName = profileName,
    nickname = nickname,
    verified = verified != 0L,
    blocked = blocked != 0L,
    lastSeen = lastSeen,
    requestState = RequestState.valueOf(requestState),
    previousPeerId = previousPeerId?.let { PeerId(it) },
)

internal fun MessageRow.toMessage(senderName: String) = Message(
    id = id,
    conversationId = conversationId,
    senderId = PeerId(senderId),
    senderName = senderName,
    outgoing = outgoing != 0L,
    body = body,
    sortKey = sortKey,
    createdAt = createdAt,
    status = MessageStatus.valueOf(status),
)

internal fun GroupRow.toGroup(members: List<PeerId>) = Group(
    id = id,
    name = name,
    adminId = PeerId(adminId),
    version = version,
    state = GroupState.valueOf(state),
    members = members,
)

internal fun RippleDatabase.findContact(peerId: PeerId): Contact? =
    contactQueries.byId(peerId.value).executeAsOneOrNull()?.toContact()

internal fun RippleDatabase.findGroup(id: String): Group? =
    groupsQueries.byId(id).executeAsOneOrNull()?.toGroup(
        groupsQueries.members(id).executeAsList().map { PeerId(it.peerId) },
    )

internal fun RippleDatabase.saveGroup(group: Group) {
    groupsQueries.saveRow(group.id, group.name, group.adminId.value, group.version, group.state.name)
    groupsQueries.clearMembers(group.id)
    group.members.forEachIndexed { index, member ->
        groupsQueries.addMember(group.id, member.value, index.toLong())
    }
}

internal fun RippleDatabase.ensurePersonalConversation(peerId: PeerId): String {
    val id = Conversation.personalId(peerId)
    conversationQueries.ensure(id, "PERSONAL", peerId.value)
    return id
}

internal fun RippleDatabase.ensureGroupConversation(groupId: String): String {
    val id = Conversation.groupId(groupId)
    conversationQueries.ensure(id, "GROUP", groupId)
    return id
}

internal fun RippleDatabase.ensureAiConversation(peerId: PeerId): String {
    conversationQueries.ensure(Conversation.AI_ID, "AI", peerId.value)
    return Conversation.AI_ID
}

/** Recalculates a sent message's status from its recipients. Never moves it backwards. */
internal fun RippleDatabase.refreshStatus(senderId: PeerId, messageId: String) {
    val row = messageQueries.byKey(senderId.value, messageId).executeAsOneOrNull() ?: return
    val statuses = deliveryQueries.forMessage(messageId).executeAsList().map { MessageStatus.valueOf(it.status) }
    val combined = MessageStatus.combine(statuses) ?: return
    if (MessageStatus.valueOf(row.status).canMoveTo(combined)) {
        messageQueries.setStatus(combined.name, senderId.value, messageId)
    }
}
