package com.example.ripple.ui.messageinfo

import com.example.ripple.model.Delivery
import com.example.ripple.model.Message

data class MessageInfoUiState(
    val message: Message? = null,
    /** One entry per recipient. Empty for a received message. */
    val deliveries: List<Delivery> = emptyList(),
)

sealed interface MessageInfoAction {
    data object Retry : MessageInfoAction
    data object Delete : MessageInfoAction
}
