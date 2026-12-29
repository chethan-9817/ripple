package com.example.ripple.data

import com.example.ripple.model.Contact
import com.example.ripple.model.Conversation
import com.example.ripple.model.Delivery
import com.example.ripple.model.Group
import com.example.ripple.model.Message
import com.example.ripple.model.PeerId
import com.example.ripple.model.User
import kotlinx.coroutines.flow.Flow

interface ProfileRepository {
    val user: Flow<User?>
    suspend fun current(): User?
    suspend fun save(user: User)
    suspend fun setDisplayName(name: String)
    suspend fun setCertificateExpiry(expiresAt: Long)
}

interface ContactRepository {
    /** Accepted contacts, including blocked ones. */
    val contacts: Flow<List<Contact>>

    /** People who wrote to us and have not been accepted or blocked yet. */
    val requests: Flow<List<Contact>>

    /** Everyone we have a record of, contact or not. */
    val known: Flow<List<Contact>>

    fun observe(peerId: PeerId): Flow<Contact?>
    suspend fun get(peerId: PeerId): Contact?

    /** Adds a contact, or accepts a waiting request. */
    suspend fun add(peerId: PeerId, nickname: String? = null)
    suspend fun rename(peerId: PeerId, nickname: String?)
    suspend fun setBlocked(peerId: PeerId, blocked: Boolean)
    suspend fun setVerified(peerId: PeerId, verified: Boolean)
    suspend fun setLastSeen(peerId: PeerId, lastSeen: Long)

    /** Records the certificate's user and flags a known user who has a new PeerID. */
    suspend fun setUserId(peerId: PeerId, userId: String)
    suspend fun dismissKeyWarning(peerId: PeerId)
    suspend fun delete(peerId: PeerId)
}

interface ConversationRepository {
    val conversations: Flow<List<Conversation>>
    fun observe(id: String): Flow<Conversation?>

    /** Creates the conversation if needed and returns its ID. */
    suspend fun openPersonal(peerId: PeerId): String
    suspend fun openAi(peerId: PeerId): String
    suspend fun setDraft(id: String, draft: String)
}

interface MessageRepository {
    /** The newest [limit] messages, oldest first. Raise the limit to load older pages. */
    fun observeLatest(conversationId: String, limit: Int): Flow<List<Message>>
    fun search(conversationId: String, text: String): Flow<List<Message>>
    fun observe(senderId: PeerId, messageId: String): Flow<Message?>
    fun observeDeliveries(messageId: String): Flow<List<Delivery>>
}

interface GroupRepository {
    val groups: Flow<List<Group>>
    fun observe(id: String): Flow<Group?>
    suspend fun get(id: String): Group?
}

interface LocalDataRepository {
    suspend fun wipe()
}
