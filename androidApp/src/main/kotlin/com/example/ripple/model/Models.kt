package com.example.ripple.model

/** The signed-in user on this phone. */
data class User(
    val peerId: PeerId,
    val userId: String,
    val displayName: String,
    val certificateExpiresAt: Long,
)

/** NONE is a person we have seen but who is not a contact and has not written to us. */
enum class RequestState { NONE, PENDING, ACCEPTED }

data class Contact(
    val peerId: PeerId,
    val userId: String?,
    /** The name this person sent us. */
    val profileName: String?,
    /** The name the user gave this person. */
    val nickname: String?,
    val verified: Boolean,
    val blocked: Boolean,
    val lastSeen: Long?,
    val requestState: RequestState,
    /** Set when this known user turned up with a new PeerID. Show a warning. */
    val previousPeerId: PeerId?,
) {
    val displayName: String get() = nickname ?: profileName ?: peerId.shortId()
}

enum class Reachability { DIRECT, MULTI_HOP, UNKNOWN }

/** A person in or recently in range. */
data class Peer(
    val peerId: PeerId,
    val name: String,
    val reachability: Reachability,
    val hops: Int?,
    val lastSeen: Long?,
    val isContact: Boolean,
    val verified: Boolean,
    val blocked: Boolean,
)

enum class ConversationType { PERSONAL, GROUP, AI }

data class Conversation(
    val id: String,
    val type: ConversationType,
    /** A PeerID for PERSONAL and AI, a group ID for GROUP. */
    val targetId: String,
    val title: String,
    val unreadCount: Int,
    val draft: String,
    val lastMessage: String?,
    val lastMessageAt: Long?,
    val lastStatus: MessageStatus?,
    /** The last message was sent from this phone. */
    val lastOutgoing: Boolean,
) {
    companion object {
        const val AI_ID = "ai"
        fun personalId(peerId: PeerId): String = "p:${peerId.value}"
        fun groupId(groupId: String): String = "g:$groupId"
    }
}

data class Message(
    /** The chatMessageId. Unique only together with [senderId]. */
    val id: String,
    val conversationId: String,
    val senderId: PeerId,
    val senderName: String,
    val outgoing: Boolean,
    val body: String,
    val sortKey: Long,
    val createdAt: Long,
    val status: MessageStatus,
)

/** How far one message has got with one recipient. */
data class Delivery(
    val peerId: PeerId,
    val name: String,
    val status: MessageStatus,
    val sentAt: Long?,
    val deliveredAt: Long?,
    val readAt: Long?,
)

/** LEAVING means we left, but the admin has not published the new member list yet. */
enum class GroupState { ACTIVE, LEAVING, REMOVED }

data class Group(
    val id: String,
    val name: String,
    val adminId: PeerId,
    val version: Long,
    val state: GroupState,
    val members: List<PeerId>,
)

object MessageLimits {
    const val MAX_BODY_BYTES = 3_000
    const val MAX_GROUP_MEMBERS = 50
    const val MAX_NAME_LENGTH = 50
}
