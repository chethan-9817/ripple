package com.example.ripple.domain

import com.example.ripple.AppConfig
import com.example.ripple.data.ConversationRepository
import com.example.ripple.model.Message
import com.example.ripple.model.MessageStatus

/** Questions for the AI PC. They use the normal send flow, as plain text. */
class AssistantActions(
    private val config: AppConfig,
    private val conversations: ConversationRepository,
    private val chat: ChatActions,
) {
    val isConfigured: Boolean get() = config.aiPeerId != null

    /** Creates the fixed AI chat. Returns null until the AI PC's PeerID is known. */
    suspend fun open(): String? = config.aiPeerId?.let { conversations.openAi(it) }

    suspend fun ask(question: String, webSearch: Boolean): Boolean {
        val text = question.trim()
        if (text.isEmpty()) return false
        return send(withPrefix(text, webSearch))
    }

    suspend fun clearContext(): Boolean = send("/reset")
    suspend fun askStatus(): Boolean = send("/status")

    fun isTooLong(question: String, webSearch: Boolean): Boolean =
        ChatActions.isTooLong(withPrefix(question.trim(), webSearch))

    private fun withPrefix(text: String, webSearch: Boolean) = if (webSearch) "/web $text" else text

    private suspend fun send(text: String): Boolean {
        val conversationId = open() ?: return false
        return chat.send(conversationId, text)
    }

    companion object {
        private val ACTIVE = setOf(MessageStatus.PENDING, MessageStatus.SENT, MessageStatus.DELIVERED)

        /** True while the newest message is a question that can still be answered. */
        fun isWaiting(messages: List<Message>): Boolean =
            messages.lastOrNull()?.let { it.outgoing && it.status in ACTIVE } == true
    }
}
