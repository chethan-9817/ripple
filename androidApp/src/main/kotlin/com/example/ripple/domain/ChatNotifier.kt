package com.example.ripple.domain

import com.example.ripple.data.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** Puts notifications on the phone's screen. */
interface NotificationPoster {
    /** [text] is null when the user hides message text. */
    fun show(conversationId: String, title: String, text: String?)
    fun cancel(conversationId: String)
    fun cancelAll()
}

/** Decides whether a new message should notify, and with how much detail. */
class ChatNotifier(
    private val poster: NotificationPoster,
    private val visibility: AppVisibility,
    private val settings: SettingsRepository,
) : MessageNotifier {
    override suspend fun onMessage(message: IncomingMessage) {
        if (visibility.isShowing(message.conversationId)) return
        val text = when {
            settings.settings.first().hideNotificationText -> null
            message.title == message.senderName -> message.body
            else -> "${message.senderName}: ${message.body}"
        }
        poster.show(message.conversationId, message.title, text)
    }
}

/** Carries a tapped notification to whichever screen handles navigation. */
class OpenChatRequests {
    private val pending = MutableStateFlow<String?>(null)
    val conversationId: StateFlow<String?> = pending.asStateFlow()

    fun request(conversationId: String) {
        pending.value = conversationId
    }

    fun handled() {
        pending.value = null
    }
}
