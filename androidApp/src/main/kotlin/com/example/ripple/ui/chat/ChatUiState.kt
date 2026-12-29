package com.example.ripple.ui.chat

import com.example.ripple.model.ConversationType
import com.example.ripple.model.Message
import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability

/** Used by the personal chat and the group chat. */
data class ChatUiState(
    val loading: Boolean = true,
    val conversationId: String = "",
    val type: ConversationType = ConversationType.PERSONAL,
    /** The other person in a personal chat. */
    val peerId: PeerId? = null,
    /** The group in a group chat. */
    val groupId: String? = null,
    val title: String = "",
    val reachability: Reachability = Reachability.UNKNOWN,
    val hops: Int? = null,
    val lastSeen: Long? = null,
    /** Oldest first. */
    val messages: List<Message> = emptyList(),
    val hasOlderMessages: Boolean = false,
    val draft: String = "",
    val draftTooLong: Boolean = false,
    val searchQuery: String = "",
    val searchResults: List<Message> = emptyList(),
    /** Show Accept and Block instead of the text field. */
    val isRequest: Boolean = false,
    val blocked: Boolean = false,
    /** This known user has a new PeerID. */
    val showKeyWarning: Boolean = false,
    /** False in a group we left or were removed from. */
    val isMember: Boolean = true,
) {
    /** Being out of range never disables Send. */
    val canSend: Boolean
        get() = draft.isNotBlank() && !draftTooLong && !isRequest && !blocked && isMember
}

sealed interface ChatAction {
    data class DraftChanged(val text: String) : ChatAction
    data object Send : ChatAction
    data class Retry(val messageId: String) : ChatAction
    data class DeleteMessage(val senderId: PeerId, val messageId: String) : ChatAction
    data object LoadOlder : ChatAction
    data class SearchChanged(val query: String) : ChatAction
    data object AcceptRequest : ChatAction
    data object Block : ChatAction
    data object DismissKeyWarning : ChatAction

    /** Send on resume and pause, so open chats are marked read and do not notify. */
    data object ScreenShown : ChatAction
    data object ScreenHidden : ChatAction
}
