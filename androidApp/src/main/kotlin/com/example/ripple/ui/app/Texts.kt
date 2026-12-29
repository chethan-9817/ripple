package com.example.ripple.ui.app

import android.content.Context
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.ripple.model.Conversation
import com.example.ripple.model.Message
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.RadioBanner
import com.example.ripple.model.Reachability
import com.example.ripple.ui.home.HomeUiState
import com.example.ripple.ui.model.Bubble
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.model.Status
import com.example.ripple.ui.screens.ChatDay
import java.util.Date

/** Turns the app's data into the texts that the screens show. */
internal class Texts(private val context: Context) {
    fun time(at: Long): String = DateFormat.getTimeFormat(context).format(Date(at))

    private fun date(at: Long): String =
        DateUtils.formatDateTime(context, at, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH)

    private fun day(at: Long): String = when {
        DateUtils.isToday(at) -> "Today"
        DateUtils.isToday(at + DateUtils.DAY_IN_MILLIS) -> "Yesterday"
        else -> date(at)
    }

    fun dayAndTime(at: Long): String = "${day(at)} at ${time(at)}"

    /** Short enough for the corner of a list row. */
    private fun recent(at: Long): String = if (DateUtils.isToday(at)) time(at) else date(at)

    fun chat(chat: Conversation, distance: String = "") = Person(
        id = chat.id,
        name = chat.title,
        distance = distance,
        preview = if (chat.draft.isNotBlank()) "Draft: ${chat.draft}" else chat.lastMessage.orEmpty(),
        time = chat.lastMessageAt?.let(::recent).orEmpty(),
        status = chat.lastStatus?.takeIf { chat.lastOutgoing && chat.lastMessage != null }?.let(::status),
        unread = chat.unreadCount,
    )

    fun bubble(message: Message, inGroup: Boolean = false) = Bubble(
        text = message.body,
        time = time(message.createdAt),
        status = if (message.outgoing) status(message.status) else null,
        id = message.id,
        senderId = message.senderId.value,
        sender = message.senderName.takeIf { inGroup && !message.outgoing },
    )

    /** Messages under the day they were written, oldest first. */
    fun days(messages: List<Message>, inGroup: Boolean): List<ChatDay> {
        val days = mutableListOf<Pair<String, MutableList<Bubble>>>()
        messages.forEach {
            val day = day(it.createdAt)
            if (days.lastOrNull()?.first != day) days += day to mutableListOf()
            days.last().second += bubble(it, inGroup)
        }
        val kind = if (inGroup) "GROUP CHAT" else "LOCAL CONVERSATION"
        return days.map { (day, bubbles) -> ChatDay("${day.uppercase()}  ·  $kind", bubbles) }
    }

    /** The mesh knows how many phones are in between, but not the distance in metres. */
    fun distance(reachability: Reachability, hops: Int?, lastSeen: Long?): String = when (reachability) {
        Reachability.DIRECT -> "Nearby"
        Reachability.MULTI_HOP -> if (hops == null) "In reach" else "$hops hops away"
        Reachability.UNKNOWN -> if (lastSeen == null) "Not seen yet" else "Last seen ${ago(lastSeen)}"
    }

    private fun ago(at: Long): String {
        val minutes = (System.currentTimeMillis() - at) / DateUtils.MINUTE_IN_MILLIS
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 24 * 60 -> "${minutes / 60} h ago"
            else -> date(at)
        }
    }

    fun status(status: MessageStatus): Status = when (status) {
        MessageStatus.PENDING -> Status.Waiting
        MessageStatus.SENT -> Status.Sent
        MessageStatus.DELIVERED -> Status.Delivered
        MessageStatus.READ -> Status.Read
        MessageStatus.UNCONFIRMED -> Status.Unconfirmed
        MessageStatus.EXPIRED -> Status.NotSent
        MessageStatus.FAILED -> Status.Failed
    }
}

@Composable
internal fun rememberTexts(): Texts {
    val context = LocalContext.current
    return remember(context) { Texts(context) }
}

/** The short text at the top of every tab. The tab itself says what is wrong. */
internal val HomeUiState.headerText: String
    get() = if (banner == RadioBanner.NONE) "Nearby on" else "Nearby off"
