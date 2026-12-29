package com.example.ripple.data

import com.example.ripple.data.db.Delivery as DeliveryRow
import com.example.ripple.data.db.RippleDatabase
import com.example.ripple.domain.AppClock
import com.example.ripple.domain.IdGenerator
import com.example.ripple.domain.Payload
import com.example.ripple.domain.PayloadCodec
import com.example.ripple.model.ConversationType
import com.example.ripple.model.GroupState
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.service.SendState

/** What a stored envelope carries. AI_TEXT is plain text for the AI PC. */
enum class OutgoingKind { TEXT, AI_TEXT, READ, PROFILE, GROUP_UPDATE, GROUP_LEAVE }

/** An envelope that is saved but not given to Mesh yet. */
data class OutboxItem(val envelopeId: String, val peerId: PeerId, val payload: String)

data class SavedMessage(val messageId: String, val recipients: List<PeerId>)

/** Peers to send to again, and those who need a new handshake before that. */
data class ResendPlan(val peers: Set<PeerId>, val needHandshake: Set<PeerId>)

/** Everything the send side saves. Each function is one transaction. */
class OutgoingStore(
    private val db: LocalDb,
    private val clock: AppClock,
    private val ids: IdGenerator,
) {
    suspend fun me(): PeerId? = db.transaction { myPeerId() }

    /** Saves a message as PENDING for each recipient. Null if this chat cannot be written to. */
    suspend fun saveMessage(conversationId: String, body: String): SavedMessage? = db.transaction {
        val me = myPeerId()
        val conversation = conversationQueries.byId(conversationId).executeAsOneOrNull()
        if (me == null || conversation == null) return@transaction null

        val type = ConversationType.valueOf(conversation.type)
        val recipients = when (type) {
            ConversationType.PERSONAL -> {
                val peer = PeerId(conversation.targetId)
                if (findContact(peer)?.blocked == true) return@transaction null
                // Writing to someone accepts them.
                contactQueries.ensure(peer.value)
                contactQueries.setRequestState(RequestState.ACCEPTED.name, peer.value)
                listOf(peer)
            }
            ConversationType.AI -> listOf(PeerId(conversation.targetId))
            ConversationType.GROUP -> {
                val group = findGroup(conversation.targetId)
                if (group == null || group.state != GroupState.ACTIVE) return@transaction null
                group.members - me
            }
        }

        val messageId = ids.newId()
        val sortKey = messageQueries.maxSortKey(conversationId).executeAsOne() + 1
        val now = clock.now()
        // With nobody else in the group there is nothing to wait for.
        val status = if (recipients.isEmpty()) MessageStatus.SENT else MessageStatus.PENDING
        messageQueries.insertRow(messageId, conversationId, me.value, 1L, body, sortKey, now, status.name, 1L)

        val kind = if (type == ConversationType.AI) OutgoingKind.AI_TEXT else OutgoingKind.TEXT
        val payload = if (type == ConversationType.AI) {
            body
        } else {
            val groupId = conversation.targetId.takeIf { type == ConversationType.GROUP }
            PayloadCodec.encode(Payload.Text(messageId, groupId, sortKey, body))
        }
        recipients.forEach { peer ->
            deliveryQueries.insertRow(
                ids.newId(), messageId, peer.value, kind.name, conversationId, payload, now, now,
            )
        }
        SavedMessage(messageId, recipients)
    }

    suspend fun queueProfile(peerId: PeerId) {
        db.transaction {
            val name = profileQueries.selectCurrent().executeAsOneOrNull()?.displayName
            if (!name.isNullOrBlank()) {
                // Only the latest name matters.
                deliveryQueries.deleteControl(OutgoingKind.PROFILE.name, "", peerId.value)
                queueControl(peerId, OutgoingKind.PROFILE, "", Payload.Profile(name), ids, clock.now())
            }
        }
    }

    /**
     * Marks a chat as read and queues read receipts if [sendReceipts].
     * Returns the peers who now have a receipt waiting.
     */
    suspend fun markRead(conversationId: String, sendReceipts: Boolean): Set<PeerId> = db.transaction {
        val conversation = conversationQueries.byId(conversationId).executeAsOneOrNull()
            ?: return@transaction emptySet()
        val unseen = messageQueries.unseen(conversationId).executeAsList()
        messageQueries.markSeen(conversationId)
        conversationQueries.setUnread(0L, conversationId)

        val allowed = when (ConversationType.valueOf(conversation.type)) {
            ConversationType.AI -> false
            ConversationType.GROUP -> true
            // Reading a request does not tell a stranger we saw it.
            ConversationType.PERSONAL ->
                findContact(PeerId(conversation.targetId))?.requestState == RequestState.ACCEPTED
        }
        if (!sendReceipts || !allowed) return@transaction emptySet()

        val bySender = unseen.groupBy({ PeerId(it.senderId) }, { it.id })
        bySender.forEach { (sender, messageIds) ->
            messageIds.chunked(MAX_READ_IDS).forEach { chunk ->
                queueControl(sender, OutgoingKind.READ, "", Payload.Read(chunk), ids, clock.now())
            }
        }
        bySender.keys
    }

    suspend fun waiting(peerId: PeerId): List<OutboxItem> = db.transaction {
        deliveryQueries.waiting(peerId.value).executeAsList().map {
            OutboxItem(it.envelopeId, PeerId(it.peerId), it.payload)
        }
    }

    suspend fun waitingPeers(): List<PeerId> = db.transaction {
        deliveryQueries.waitingPeers().executeAsList().map { PeerId(it) }
    }

    suspend fun markHanded(envelopeId: String) {
        db.transaction { deliveryQueries.markHanded(clock.now(), envelopeId) }
    }

    suspend fun markFailed(envelopeId: String) {
        db.transaction { moveStatus(envelopeId, MessageStatus.FAILED) }
    }

    suspend fun applyMeshState(envelopeId: String, state: SendState) {
        val status = when (state) {
            SendState.QUEUED -> return
            SendState.AWAITING_ACK -> MessageStatus.SENT
            SendState.DELIVERED -> MessageStatus.DELIVERED
            SendState.UNCONFIRMED -> MessageStatus.UNCONFIRMED
            // We delete the row when we cancel, so this only happens if Mesh gave up by itself.
            SendState.EXPIRED, SendState.CANCELLED -> MessageStatus.EXPIRED
        }
        db.transaction { moveStatus(envelopeId, status) }
    }

    /** Gives a returning peer's unsuccessful envelopes new IDs, if they are recent enough. */
    suspend fun prepareResend(peerId: PeerId): ResendPlan = db.transaction {
        val rows = deliveryQueries.resendable(peerId.value, clock.now() - RESEND_WINDOW_MILLIS).executeAsList()
            // Asking again could get two answers, so the user has to retry by hand.
            .filterNot { it.kind == OutgoingKind.AI_TEXT.name && it.status == MessageStatus.UNCONFIRMED.name }
        resubmit(rows, keepAge = true)
    }

    /** The user tapped Retry. This starts a new 24-hour window. */
    suspend fun prepareRetry(messageId: String): ResendPlan = db.transaction {
        val rows = deliveryQueries.forMessage(messageId).executeAsList()
            .filter { MessageStatus.valueOf(it.status).canRetry }
        resubmit(rows, keepAge = false)
    }

    /** Ends sends that can no longer finish and clears out old records. */
    suspend fun expireOld() {
        db.transaction {
            val now = clock.now()
            deliveryQueries.waitingSinceBefore(now - RESEND_WINDOW_MILLIS).executeAsList()
                .forEach { moveStatus(it.envelopeId, MessageStatus.EXPIRED) }
            // Mesh keeps an envelope for at most 10 minutes. If we missed its last word, decide here.
            deliveryQueries.handedSinceBefore(now - MESH_TIMEOUT_MILLIS).executeAsList().forEach {
                val sent = it.status == MessageStatus.SENT.name
                moveStatus(it.envelopeId, if (sent) MessageStatus.UNCONFIRMED else MessageStatus.EXPIRED)
            }
            deliveryQueries.deleteOldControl(now - RESEND_WINDOW_MILLIS)
            receivedEnvelopeQueries.deleteBefore(now - RECEIVED_KEEP_MILLIS)
        }
    }

    /** Returns the envelopes to cancel in Mesh. */
    suspend fun deleteMessage(senderId: PeerId, messageId: String): List<String> = db.transaction {
        val row = messageQueries.byKey(senderId.value, messageId).executeAsOneOrNull()
            ?: return@transaction emptyList()
        val toCancel = if (row.outgoing == 1L) {
            deliveryQueries.forMessage(messageId).executeAsList().cancellable()
        } else {
            emptyList()
        }
        if (row.outgoing == 1L) deliveryQueries.deleteForMessage(messageId)
        messageQueries.removeRow(senderId.value, messageId)
        val unread = messageQueries.unseen(row.conversationId).executeAsList().size
        conversationQueries.setUnread(unread.toLong(), row.conversationId)
        toCancel
    }

    /** Returns the envelopes to cancel in Mesh. */
    suspend fun deleteConversation(conversationId: String): List<String> = db.transaction {
        val toCancel = deliveryQueries.forConversation(conversationId, ::DeliveryRow).executeAsList().cancellable()
        deliveryQueries.deleteForConversation(conversationId)
        messageQueries.removeConversation(conversationId)
        val row = conversationQueries.byId(conversationId).executeAsOneOrNull()
        val activeGroup = row?.type == ConversationType.GROUP.name &&
            findGroup(row.targetId)?.state == GroupState.ACTIVE
        if (activeGroup) {
            // Still a member, so the empty chat stays in the list.
            conversationQueries.setUnread(0L, conversationId)
            conversationQueries.setDraft("", conversationId)
        } else {
            conversationQueries.deleteRow(conversationId)
        }
        toCancel
    }

    private fun List<DeliveryRow>.cancellable(): List<String> =
        filter { it.handedToMesh == 1L && it.status == MessageStatus.PENDING.name }.map { it.envelopeId }

    private fun RippleDatabase.moveStatus(envelopeId: String, next: MessageStatus) {
        val row = deliveryQueries.byEnvelope(envelopeId).executeAsOneOrNull() ?: return
        if (!MessageStatus.valueOf(row.status).canMoveTo(next)) return
        val now = clock.now()
        val messageId = row.messageId
        if (messageId == null && (next == MessageStatus.DELIVERED || next == MessageStatus.FAILED)) {
            deliveryQueries.deleteEnvelope(envelopeId)
            return
        }
        deliveryQueries.setStatus(next.name, now, envelopeId)
        if (next == MessageStatus.SENT) deliveryQueries.setSentAt(now, envelopeId)
        if (next == MessageStatus.DELIVERED) deliveryQueries.setDeliveredAt(now, envelopeId)
        val me = myPeerId()
        if (messageId != null && me != null) refreshStatus(me, messageId)
    }

    private fun RippleDatabase.resubmit(rows: List<DeliveryRow>, keepAge: Boolean): ResendPlan {
        val now = clock.now()
        val me = myPeerId()
        rows.forEach { row ->
            deliveryQueries.resubmit(
                newEnvelopeId = ids.newId(),
                createdAt = if (keepAge) row.createdAt else now,
                updatedAt = now,
                oldEnvelopeId = row.envelopeId,
            )
            val messageId = row.messageId
            if (messageId != null && me != null) {
                val message = messageQueries.byKey(me.value, messageId).executeAsOneOrNull()
                if (message != null && MessageStatus.valueOf(message.status).canRetry) {
                    messageQueries.setStatus(MessageStatus.PENDING.name, me.value, messageId)
                }
            }
        }
        return ResendPlan(
            peers = rows.map { PeerId(it.peerId) }.toSet(),
            // The peer may have restarted and lost its session.
            needHandshake = rows.filter { it.status == MessageStatus.UNCONFIRMED.name }
                .map { PeerId(it.peerId) }.toSet(),
        )
    }

    private companion object {
        const val RESEND_WINDOW_MILLIS = 24L * 60 * 60 * 1000
        const val MESH_TIMEOUT_MILLIS = 15L * 60 * 1000
        const val RECEIVED_KEEP_MILLIS = 7L * 24 * 60 * 60 * 1000
        const val MAX_READ_IDS = 50
    }
}

internal fun RippleDatabase.myPeerId(): PeerId? =
    profileQueries.selectCurrent().executeAsOneOrNull()?.let { PeerId(it.peerId) }

internal fun RippleDatabase.queueControl(
    peerId: PeerId,
    kind: OutgoingKind,
    refId: String,
    payload: Payload,
    ids: IdGenerator,
    now: Long,
) {
    deliveryQueries.insertRow(
        ids.newId(), null, peerId.value, kind.name, refId, PayloadCodec.encode(payload), now, now,
    )
}
