package com.example.ripple.model

/** [rank] orders the statuses. A normal update may only move to a higher rank. */
enum class MessageStatus(val rank: Int) {
    PENDING(0),
    SENT(1),
    FAILED(2),
    EXPIRED(2),
    UNCONFIRMED(2),
    DELIVERED(3),
    READ(4);

    fun canMoveTo(next: MessageStatus): Boolean = next.rank > rank

    /** Only these may be reset to PENDING, by a resend or a manual retry. */
    val canRetry: Boolean get() = this == FAILED || this == EXPIRED || this == UNCONFIRMED

    companion object {
        /**
         * One status for a message with several recipients: the least advanced one.
         * So a group message is DELIVERED only once every member has received it.
         */
        fun combine(statuses: List<MessageStatus>): MessageStatus? =
            statuses.minWithOrNull(compareBy<MessageStatus> { it.rank }.thenBy { it.ordinal })
    }
}
