package com.example.ripple.ui.messageinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ripple.data.MessageRepository
import com.example.ripple.domain.ChatActions
import com.example.ripple.model.PeerId
import com.example.ripple.ui.stateFor
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class MessageInfoViewModel(
    private val senderId: PeerId,
    private val messageId: String,
    messages: MessageRepository,
    private val chat: ChatActions,
) : ViewModel() {
    val state: StateFlow<MessageInfoUiState> =
        combine(messages.observe(senderId, messageId), messages.observeDeliveries(messageId)) { message, rows ->
            // Another sender's message may share this ID, so deliveries count only for our own.
            MessageInfoUiState(message, if (message?.outgoing == true) rows else emptyList())
        }.stateFor(this, MessageInfoUiState())

    fun onAction(action: MessageInfoAction) {
        when (action) {
            MessageInfoAction.Retry -> viewModelScope.launch { chat.retry(messageId) }
            MessageInfoAction.Delete -> viewModelScope.launch { chat.deleteMessage(senderId, messageId) }
        }
    }
}
