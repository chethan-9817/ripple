package com.example.ripple.domain

import com.example.ripple.data.OutgoingStore
import com.example.ripple.data.SettingsRepository
import com.example.ripple.model.MessageLimits
import com.example.ripple.model.PeerId
import com.example.ripple.service.MeshService
import kotlinx.coroutines.flow.first

/** What a user can do in a chat. The UI sees the results through the database. */
class ChatActions(
    private val store: OutgoingStore,
    private val outbox: Outbox,
    private val mesh: MeshService,
    private val settings: SettingsRepository,
) {
    /** Returns false if the text is empty or too long, or this chat cannot be written to. */
    suspend fun send(conversationId: String, text: String): Boolean {
        val body = text.trim()
        if (body.isEmpty() || isTooLong(body)) return false
        val saved = store.saveMessage(conversationId, body) ?: return false
        outbox.requestFlush(saved.recipients)
        return true
    }

    suspend fun retry(messageId: String) {
        val plan = outbox.whilePaused { store.prepareRetry(messageId) }
        outbox.resend(plan)
    }

    suspend fun deleteMessage(senderId: PeerId, messageId: String) {
        val envelopes = outbox.whilePaused { store.deleteMessage(senderId, messageId) }
        envelopes.forEach { mesh.cancel(it) }
    }

    suspend fun deleteConversation(conversationId: String) {
        val envelopes = outbox.whilePaused { store.deleteConversation(conversationId) }
        envelopes.forEach { mesh.cancel(it) }
    }

    suspend fun markRead(conversationId: String) {
        val sendReceipts = settings.settings.first().readReceipts
        outbox.requestFlush(store.markRead(conversationId, sendReceipts))
    }

    companion object {
        fun isTooLong(text: String): Boolean =
            text.trim().encodeToByteArray().size > MessageLimits.MAX_BODY_BYTES
    }
}
