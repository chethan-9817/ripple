package com.example.ripple.domain

/** A message that was just saved, with what a notification needs. */
data class IncomingMessage(
    val conversationId: String,
    /** The person, the group or "AI". */
    val title: String,
    val senderName: String,
    val body: String,
)

fun interface MessageNotifier {
    suspend fun onMessage(message: IncomingMessage)
}
