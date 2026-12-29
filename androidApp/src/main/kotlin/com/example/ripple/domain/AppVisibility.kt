package com.example.ripple.domain

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Knows whether the app is on screen, and which chat is open. */
class AppVisibility {
    private val inForeground = MutableStateFlow(false)
    private val openChat = MutableStateFlow<String?>(null)

    val foreground: StateFlow<Boolean> = inForeground.asStateFlow()

    fun setForeground(visible: Boolean) {
        inForeground.value = visible
    }

    fun chatShown(conversationId: String) {
        openChat.value = conversationId
    }

    /** Ignored if another chat has opened in the meantime. */
    fun chatHidden(conversationId: String) {
        openChat.update { if (it == conversationId) null else it }
    }

    fun isShowing(conversationId: String): Boolean = inForeground.value && openChat.value == conversationId
}
