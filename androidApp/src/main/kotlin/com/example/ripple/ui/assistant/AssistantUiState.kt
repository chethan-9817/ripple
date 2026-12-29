package com.example.ripple.ui.assistant

import com.example.ripple.model.Message

data class AssistantUiState(
    /** False until the AI PC's PeerID is set in AppConfig. */
    val configured: Boolean = false,
    val reachable: Boolean = false,
    /** Oldest first. */
    val messages: List<Message> = emptyList(),
    val hasOlderMessages: Boolean = false,
    val draft: String = "",
    val draftTooLong: Boolean = false,
    val webSearch: Boolean = false,
    /** A question is on its way or being answered. */
    val waiting: Boolean = false,
) {
    val canSend: Boolean get() = configured && draft.isNotBlank() && !draftTooLong
}

sealed interface AssistantAction {
    data class DraftChanged(val text: String) : AssistantAction
    data class SetWebSearch(val enabled: Boolean) : AssistantAction
    data object Send : AssistantAction
    data object ClearContext : AssistantAction
    data object AskStatus : AssistantAction
    data class Retry(val messageId: String) : AssistantAction
    data class DeleteMessage(val message: Message) : AssistantAction
    data object LoadOlder : AssistantAction
    data object ScreenShown : AssistantAction
    data object ScreenHidden : AssistantAction
}
