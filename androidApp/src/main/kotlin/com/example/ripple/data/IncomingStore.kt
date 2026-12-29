package com.example.ripple.data

import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.domain.AppClock
import com.example.ripple.domain.IncomingMessage
import com.example.ripple.domain.Payload
import com.example.ripple.model.GroupState
import com.example.ripple.model.MessageLimits
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState

sealed interface IncomingResult {
    /**
     * Saved. [message] is set only when there is something new to show.
     * [notify] lists peers who now have an envelope waiting.
     */
    data class Accepted(
        val message: IncomingMessage? = null,
        val notify: Set<PeerId> = emptySet(),
    ) : IncomingResult
    data object Refused : IncomingResult
}

/**
 * Everything the receive side saves. Each accepted envelope is recorded in the
 * same transaction as its content.
 */
class IncomingStore(
    private val db: LocalDb,
    private val clock: AppClock,
) {
    suspend fun isKnown(sourceId: PeerId, envelopeId: String): Boolean = db.transaction {
        receivedEnvelopeQueries.countRows(sourceId.value, envelopeId).executeAsOne() > 0L
    }

    suspend fun isBlocked(sourceId: PeerId): Boolean = db.transaction { findContact(sourceId)?.blocked == true }

    /** For envelopes with nothing to save, such as handshakes. */
    suspend fun record(sourceId: PeerId, envelopeId: String) {
        db.transaction { recordEnvelope(sourceId, envelopeId) }
    }

    suspend fun saveText(sourceId: PeerId, envelopeId: String, text: Payload.Text): IncomingResult =
        db.transaction {
            if (text.body.encodeToByteArray().size > MessageLimits.MAX_BODY_BYTES) {
                return@transaction IncomingResult.Refused
            }
            val groupId = text.groupId
            val group = groupId?.let { findGroup(it) }
            if (groupId != null) {
                val allowed = group != null && group.state == GroupState.ACTIVE && sourceId in group.members
                if (!allowed) return@transaction IncomingResult.Refused
            }
            recordEnvelope(sourceId, envelopeId)
            if (messageQueries.byKey(sourceId.value, text.chatMessageId).executeAsOneOrNull() != null) {
                // A resend of something we already have, or have deleted.
                return@transaction IncomingResult.Accepted()
            }

            contactQueries.ensure(sourceId.value)
            val conversationId = if (groupId != null) {
                ensureGroupConversation(groupId)
            } else {
                if (findContact(sourceId)?.requestState == RequestState.NONE) {
                    contactQueries.setRequestState(RequestState.PENDING.name, sourceId.value)
                }
                ensurePersonalConversation(sourceId)
            }
            // Stops one bad sortKey from pushing every later message out of order.
            val newest = messageQueries.maxSortKey(conversationId).executeAsOne()
            val sortKey = text.sortKey.coerceAtMost(newest + MAX_SORT_KEY_JUMP)
            insertIncoming(text.chatMessageId, conversationId, sourceId, text.body, sortKey)

            val senderName = findContact(sourceId)?.displayName ?: sourceId.shortId()
            IncomingResult.Accepted(
                IncomingMessage(conversationId, group?.name ?: senderName, senderName, text.body),
            )
        }

    /** AI replies are plain text, so the envelope ID and the local order are used. */
    suspend fun saveAiReply(aiPeerId: PeerId, envelopeId: String, body: String): IncomingResult = db.transaction {
        recordEnvelope(aiPeerId, envelopeId)
        val conversationId = ensureAiConversation(aiPeerId)
        val sortKey = messageQueries.maxSortKey(conversationId).executeAsOne() + 1
        insertIncoming(envelopeId, conversationId, aiPeerId, body, sortKey)
        IncomingResult.Accepted(IncomingMessage(conversationId, "AI", "AI", body))
    }

    /** Only touches messages that were sent to [sourceId]. Other IDs are ignored. */
    suspend fun saveRead(sourceId: PeerId, envelopeId: String, read: Payload.Read): IncomingResult = db.transaction {
        recordEnvelope(sourceId, envelopeId)
        val me = myPeerId()
        val now = clock.now()
        if (me != null) {
            read.chatMessageIds.distinct().forEach { messageId ->
                deliveryQueries.forMessage(messageId).executeAsList()
                    .filter { it.peerId == sourceId.value }
                    .filter { MessageStatus.valueOf(it.status).canMoveTo(MessageStatus.READ) }
                    .forEach { row ->
                        deliveryQueries.setStatus(MessageStatus.READ.name, now, row.envelopeId)
                        deliveryQueries.setDeliveredAt(now, row.envelopeId)
                        deliveryQueries.setReadAt(now, row.envelopeId)
                        refreshStatus(me, messageId)
                    }
            }
        }
        IncomingResult.Accepted()
    }

    suspend fun saveProfile(sourceId: PeerId, envelopeId: String, profile: Payload.Profile): IncomingResult =
        db.transaction {
            recordEnvelope(sourceId, envelopeId)
            contactQueries.ensure(sourceId.value)
            val name = profile.displayName.trim().take(MessageLimits.MAX_NAME_LENGTH)
            contactQueries.setProfileName(name.ifEmpty { null }, sourceId.value)
            IncomingResult.Accepted()
        }

    private fun RippleDatabase.recordEnvelope(sourceId: PeerId, envelopeId: String) {
        receivedEnvelopeQueries.insertRow(sourceId.value, envelopeId, clock.now())
    }

    private fun RippleDatabase.insertIncoming(
        messageId: String,
        conversationId: String,
        senderId: PeerId,
        body: String,
        sortKey: Long,
    ) {
        messageQueries.insertRow(
            messageId, conversationId, senderId.value, 0L, body, sortKey, clock.now(),
            MessageStatus.DELIVERED.name, 0L,
        )
        conversationQueries.addUnread(conversationId)
    }

    private companion object {
        const val MAX_SORT_KEY_JUMP = 1_000_000L
    }
}
