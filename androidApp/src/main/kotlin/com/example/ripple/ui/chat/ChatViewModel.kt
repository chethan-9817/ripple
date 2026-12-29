package com.example.ripple.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.ConversationRepository
import com.example.ripple.data.GroupRepository
import com.example.ripple.data.MessageRepository
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.ChatActions
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.NotificationPoster
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.model.ConversationType
import com.example.ripple.model.GroupState
import com.example.ripple.model.Message
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.ui.ChatPresence
import com.example.ripple.ui.DraftEditor
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** For personal and group chats. The conversation ID says which. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val conversationId: String,
    conversations: ConversationRepository,
    private val messages: MessageRepository,
    private val contacts: ContactRepository,
    private val groups: GroupRepository,
    private val directory: PeerDirectory,
    private val chat: ChatActions,
    private val people: ContactActions,
    visibility: AppVisibility,
    poster: NotificationPoster,
) : ViewModel() {
    private val peerId: PeerId? =
        if (conversationId.startsWith("p:")) PeerId.parseOrNull(conversationId.drop(2)) else null
    private val groupId: String? = if (conversationId.startsWith("g:")) conversationId.drop(2) else null

    private val draft = DraftEditor(conversationId, conversations, viewModelScope)
    private val presence = ChatPresence(conversationId, conversations, chat, visibility, poster, viewModelScope)
    private val query = MutableStateFlow("")
    private val limit = MutableStateFlow(PAGE_SIZE)

    /** One extra row shows whether there are older messages. */
    private val page: Flow<List<Message>> = limit.flatMapLatest { messages.observeLatest(conversationId, it + 1) }

    private val found: Flow<List<Message>> = query.flatMapLatest { text ->
        if (text.isBlank()) flowOf(emptyList()) else messages.search(conversationId, text.trim())
    }

    val state: StateFlow<ChatUiState> =
        combine(header(), page, draft.text, query, found) { header, rows, text, searchText, results ->
            val shown = limit.value
            header.copy(
                loading = false,
                messages = rows.takeLast(shown),
                hasOlderMessages = rows.size > shown,
                draft = text,
                draftTooLong = ChatActions.isTooLong(text),
                searchQuery = searchText,
                searchResults = results,
            )
        }.stateFor(this, ChatUiState(conversationId = conversationId, peerId = peerId, groupId = groupId))

    fun onAction(action: ChatAction) {
        when (action) {
            is ChatAction.DraftChanged -> draft.change(action.text)
            ChatAction.Send -> if (state.value.canSend) draft.send { chat.send(conversationId, it) }
            is ChatAction.Retry -> launchAction { chat.retry(action.messageId) }
            is ChatAction.DeleteMessage -> launchAction { chat.deleteMessage(action.senderId, action.messageId) }
            ChatAction.LoadOlder -> if (state.value.hasOlderMessages) limit.update { it + PAGE_SIZE }
            is ChatAction.SearchChanged -> query.value = action.query
            ChatAction.AcceptRequest -> withPeer { people.add(it) }
            ChatAction.Block -> withPeer { people.setBlocked(it, true) }
            ChatAction.DismissKeyWarning -> withPeer { people.dismissKeyWarning(it) }
            ChatAction.ScreenShown -> presence.shown()
            ChatAction.ScreenHidden -> {
                presence.hidden()
                draft.saveNow()
            }
        }
    }

    private fun header(): Flow<ChatUiState> {
        val base = ChatUiState(conversationId = conversationId, peerId = peerId, groupId = groupId)
        return when {
            peerId != null -> combine(directory.observe(peerId), contacts.observe(peerId)) { peer, contact ->
                base.copy(
                    type = ConversationType.PERSONAL,
                    title = peer.name,
                    reachability = peer.reachability,
                    hops = peer.hops,
                    lastSeen = peer.lastSeen,
                    isRequest = contact?.requestState == RequestState.PENDING,
                    blocked = peer.blocked,
                    showKeyWarning = contact?.previousPeerId != null,
                )
            }
            groupId != null -> groups.observe(groupId).map { group ->
                base.copy(
                    type = ConversationType.GROUP,
                    title = group?.name.orEmpty(),
                    isMember = group?.state == GroupState.ACTIVE,
                )
            }
            else -> flowOf(base.copy(isMember = false))
        }
    }

    private fun launchAction(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun withPeer(block: suspend (PeerId) -> Unit) {
        peerId?.let { peer -> launchAction { block(peer) } }
    }

    private companion object {
        const val PAGE_SIZE = 50
    }
}
