package com.example.ripple.ui

import com.example.ripple.data.ConversationRepository
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.ChatActions
import com.example.ripple.domain.NotificationPoster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Marks a chat as read while it is on screen, and stops it from notifying. */
internal class ChatPresence(
    private val conversationId: String,
    conversations: ConversationRepository,
    private val chat: ChatActions,
    private val visibility: AppVisibility,
    private val poster: NotificationPoster,
    scope: CoroutineScope,
) {
    private val onScreen = MutableStateFlow(false)

    init {
        val unread = conversations.observe(conversationId).map { it?.unreadCount ?: 0 }.distinctUntilChanged()
        scope.launch {
            combine(onScreen, unread) { shown, count -> shown && count > 0 }.collect { needsReading ->
                if (needsReading) chat.markRead(conversationId)
            }
        }
    }

    fun shown() {
        visibility.chatShown(conversationId)
        poster.cancel(conversationId)
        onScreen.value = true
    }

    fun hidden() {
        visibility.chatHidden(conversationId)
        onScreen.value = false
    }
}
