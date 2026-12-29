package com.example.ripple.domain

import com.example.ripple.data.ContactRepository
import com.example.ripple.data.OutgoingStore
import com.example.ripple.data.ProfileRepository
import com.example.ripple.model.Conversation
import com.example.ripple.model.MessageLimits
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.model.ScanResult
import kotlinx.coroutines.flow.first

/** The text inside a Ripple QR code. */
object ContactCode {
    private const val PREFIX = "ripple:"

    fun encode(peerId: PeerId): String = PREFIX + peerId.value
    fun decode(text: String): PeerId? = PeerId.parseOrNull(text.trim().removePrefix(PREFIX))
}

data class ScanOutcome(val result: ScanResult, val peerId: PeerId?)

class ContactActions(
    private val contacts: ContactRepository,
    private val profile: ProfileRepository,
    private val outgoing: OutgoingStore,
    private val outbox: Outbox,
    private val sessions: SessionManager,
    private val directory: PeerDirectory,
    private val chat: ChatActions,
) {
    /** Adds a contact or accepts a request. */
    suspend fun add(peerId: PeerId) {
        contacts.add(peerId)
        askForName(peerId)
    }

    suspend fun rename(peerId: PeerId, name: String) =
        contacts.rename(peerId, name.trim().take(MessageLimits.MAX_NAME_LENGTH))

    suspend fun setBlocked(peerId: PeerId, blocked: Boolean) = contacts.setBlocked(peerId, blocked)

    suspend fun dismissKeyWarning(peerId: PeerId) = contacts.dismissKeyWarning(peerId)

    /** Deletes the contact together with the chat. */
    suspend fun delete(peerId: PeerId) {
        chat.deleteConversation(Conversation.personalId(peerId))
        contacts.delete(peerId)
    }

    /**
     * Handles a scanned code. With [expected] it must be that person's code.
     * Without it, the scanned person is added. Either way a match counts as verified.
     */
    suspend fun scan(text: String, expected: PeerId?): ScanOutcome {
        val scanned = ContactCode.decode(text) ?: return ScanOutcome(ScanResult.NOT_A_RIPPLE_CODE, null)
        if (scanned == profile.current()?.peerId) return ScanOutcome(ScanResult.OWN_CODE, scanned)
        if (expected != null && scanned != expected) return ScanOutcome(ScanResult.MISMATCH, scanned)
        val isNew = contacts.get(scanned)?.requestState != RequestState.ACCEPTED
        add(scanned)
        contacts.setVerified(scanned, true)
        val result = if (isNew && expected == null) ScanResult.CONTACT_ADDED else ScanResult.VERIFIED
        return ScanOutcome(result, scanned)
    }

    /** Saves our own name and tells every contact, now or when they are next in range. */
    suspend fun setOwnName(name: String) {
        val clean = name.trim().take(MessageLimits.MAX_NAME_LENGTH)
        if (clean.isEmpty()) return
        profile.setDisplayName(clean)
        val people = contacts.contacts.first().filterNot { it.blocked }.map { it.peerId }
        people.forEach { outgoing.queueProfile(it) }
        outbox.requestFlush(people.filter { directory.isInRange(it) })
    }

    /** Names are exchanged once a session is ready, so open one if we can. */
    private suspend fun askForName(peerId: PeerId) {
        val me = outgoing.me() ?: return
        if (contacts.get(peerId)?.profileName == null && directory.isInRange(peerId)) sessions.start(me, peerId)
    }
}
