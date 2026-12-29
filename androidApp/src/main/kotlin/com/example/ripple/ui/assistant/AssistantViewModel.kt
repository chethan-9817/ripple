package com.example.ripple.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ConversationRepository
import com.example.ripple.data.MessageRepository
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.AssistantActions
import com.example.ripple.domain.ChatActions
import com.example.ripple.domain.NotificationPoster
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.model.Conversation
import com.example.ripple.model.Message
import com.example.ripple.ui.ChatPresence
import com.example.ripple.ui.DraftEditor
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantViewModel(
    conversations: ConversationRepository,
    messages: MessageRepository,
    directory: PeerDirectory,
    private val assistant: AssistantActions,
    private val chat: ChatActions,
    visibility: AppVisibility,
    poster: NotificationPoster,
) : ViewModel() {
    private val draft = DraftEditor(Conversation.AI_ID, conversations, viewModelScope)
    private val presence =
        ChatPresence(Conversation.AI_ID, conversations, chat, visibility, poster, viewModelScope)
    private val webSearch = MutableStateFlow(false)
    private val limit = MutableStateFlow(PAGE_SIZE)

    private val page: Flow<List<Message>> =
        limit.flatMapLatest { messages.observeLatest(Conversation.AI_ID, it + 1) }

    val state: StateFlow<AssistantUiState> =
        combine(page, draft.text, webSearch, directory.aiReachable) { rows, text, web, reachable ->
            val shown = limit.value
            AssistantUiState(
                configured = assistant.isConfigured,
                reachable = reachable,
                messages = rows.takeLast(shown),
                hasOlderMessages = rows.size > shown,
                draft = text,
                draftTooLong = assistant.isTooLong(text, web),
                webSearch = web,
                waiting = AssistantActions.isWaiting(rows),
            )
        }.stateFor(this, AssistantUiState(configured = assistant.isConfigured))

    init {
        // The chat must exist before a draft can be saved in it.
        viewModelScope.launch { assistant.open() }
    }

    fun onAction(action: AssistantAction) {
        when (action) {
            is AssistantAction.DraftChanged -> draft.change(action.text)
            is AssistantAction.SetWebSearch -> webSearch.value = action.enabled
            AssistantAction.Send -> if (state.value.canSend) {
                val web = webSearch.value
                draft.send { assistant.ask(it, web) }
            }
            AssistantAction.ClearContext -> viewModelScope.launch { assistant.clearContext() }
            AssistantAction.AskStatus -> viewModelScope.launch { assistant.askStatus() }
            is AssistantAction.Retry -> viewModelScope.launch { chat.retry(action.messageId) }
            is AssistantAction.DeleteMessage -> viewModelScope.launch {
                chat.deleteMessage(action.message.senderId, action.message.id)
            }
            AssistantAction.LoadOlder -> if (state.value.hasOlderMessages) limit.update { it + PAGE_SIZE }
            AssistantAction.ScreenShown -> presence.shown()
            AssistantAction.ScreenHidden -> {
                presence.hidden()
                draft.saveNow()
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
