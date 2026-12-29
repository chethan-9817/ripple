package com.example.ripple.ui.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.model.Delivery
import com.example.ripple.model.Reachability
import com.example.ripple.ui.assistant.AssistantAction
import com.example.ripple.ui.assistant.AssistantViewModel
import com.example.ripple.ui.chat.ChatAction
import com.example.ripple.ui.chat.ChatUiState
import com.example.ripple.ui.chat.ChatViewModel
import com.example.ripple.ui.components.AiReply
import com.example.ripple.ui.components.AppButton
import com.example.ripple.ui.components.ChatBubble
import com.example.ripple.ui.components.ChatHeader
import com.example.ripple.ui.components.Chip
import com.example.ripple.ui.components.Composer
import com.example.ripple.ui.components.EmptyNote
import com.example.ripple.ui.components.Eyebrow
import com.example.ripple.ui.components.Gap
import com.example.ripple.ui.components.PersonRow
import com.example.ripple.ui.components.RippleScreen
import com.example.ripple.ui.components.StatusBanner
import com.example.ripple.ui.components.T
import com.example.ripple.ui.messageinfo.MessageInfoAction
import com.example.ripple.ui.messageinfo.MessageInfoViewModel
import com.example.ripple.ui.screens.ChatScreen
import com.example.ripple.ui.screens.MessageInfoScreen
import com.example.ripple.ui.screens.SearchScreen
import com.example.ripple.ui.theme.LocalRipple

@Composable
internal fun ChatPage(conversationId: String, nav: Nav) {
    val model = koinViewModel<ChatViewModel>(conversationId)
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    var connectedShown by rememberSaveable { mutableStateOf(true) }
    WhileOnScreen(conversationId, { model.onAction(ChatAction.ScreenShown) }, { model.onAction(ChatAction.ScreenHidden) })

    val group = state.groupId
    val online = group != null || state.reachability != Reachability.UNKNOWN
    val distance = texts.distance(state.reachability, state.hops, state.lastSeen)
    val status = if (group != null) "Local group" else if (online) "Online · $distance" else distance
    val openInfo = { if (group != null) nav.open(Page.GroupInfo, group) else state.peerId?.let { nav.open(Page.Person, it.value) } ?: Unit }
    val banner: (@Composable () -> Unit)? = when {
        state.loading -> null
        state.showKeyWarning -> ({
            StatusBanner("${state.title} has a new Ripple ID. Scan their code to be sure it is them.", bad = true) { model.onAction(ChatAction.DismissKeyWarning) }
        })
        group == null && !online -> ({ StatusBanner("Out of range. Messages wait until you are close.", bad = true) })
        group == null && connectedShown -> ({ StatusBanner("Connected to ${state.title} · $distance") { connectedShown = false } })
        else -> null
    }
    val failed = state.messages.lastOrNull { it.outgoing && it.status.canRetry }
    ChatScreen(
        header = { ChatHeader(state.title, "●  $status", null, nav.back, openInfo, online, portrait = group == null) },
        days = texts.days(state.messages, inGroup = group != null),
        onBubble = { bubble -> { nav.open(Page.MessageInfo, "${bubble.senderId}/${bubble.id}") } },
        bottom = { ChatBottom(state, model::onAction, openInfo) },
        banner = banner,
        top = {
            if (state.hasOlderMessages) {
                AppButton("Show older messages", primary = false) { model.onAction(ChatAction.LoadOlder) }
                Gap(18)
            }
            if (!state.loading && state.messages.isEmpty()) EmptyNote("No messages yet. Say hello!")
        },
    ) {
        if (failed != null) {
            Gap(8)
            AppButton("Retry failed message", false, modifier = Modifier.align(Alignment.End).width(278.dp)) { model.onAction(ChatAction.Retry(failed.id)) }
        }
    }
}

/** The message box, or what to do instead when nothing can be written. */
@Composable
private fun ChatBottom(state: ChatUiState, onAction: (ChatAction) -> Unit, openInfo: () -> Unit) {
    val side = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
    when {
        state.loading -> {}
        state.isRequest && !state.blocked -> Column(side) {
            EmptyNote("${state.title} is not in your contacts yet.")
            Gap(10)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AppButton("Block", primary = false, modifier = Modifier.weight(1f)) { onAction(ChatAction.Block) }
                AppButton("Accept", modifier = Modifier.weight(1f)) { onAction(ChatAction.AcceptRequest) }
            }
        }
        state.blocked -> Column(side) {
            EmptyNote("You blocked ${state.title}.")
            Gap(10)
            AppButton("Open profile", primary = false, onClick = openInfo)
        }
        !state.isMember -> Column(side) { EmptyNote("You are no longer in this group.") }
        else -> Column {
            if (state.draftTooLong) TooLong()
            Composer(state.draft, "Write a message", { onAction(ChatAction.DraftChanged(it)) }) { onAction(ChatAction.Send) }
        }
    }
}

@Composable
private fun TooLong() =
    T("This message is too long to send.", 12, LocalRipple.current.bad, FontWeight.SemiBold, Modifier.padding(start = 24.dp, top = 6.dp))

@Composable
internal fun ChatSearchPage(conversationId: String, nav: Nav) {
    val model = koinViewModel<ChatViewModel>(conversationId)
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    val found = state.searchResults
    SearchScreen(
        "Search messages", "Search in ${state.title}", state.searchQuery, { model.onAction(ChatAction.SearchChanged(it)) },
        if (state.searchQuery.isBlank()) "TYPE A WORD" else if (found.size == 1) "1 MATCH" else "${found.size} MATCHES", nav.back,
    ) {
        found.forEach { message ->
            key(message.senderId.value, message.id) {
                T("${message.senderName} · ${texts.dayAndTime(message.createdAt)}", 11, LocalRipple.current.muted)
                ChatBubble(texts.bubble(message)) { nav.open(Page.MessageInfo, "${message.senderId.value}/${message.id}") }
            }
        }
    }
}

@Composable
internal fun MessageInfoPage(senderId: String, messageId: String, nav: Nav) {
    val model = koinViewModel<MessageInfoViewModel>(senderId, messageId)
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    var deleting by rememberSaveable { mutableStateOf(false) }
    val message = state.message
    val only = state.deliveries.singleOrNull()
    val sub = when {
        message == null -> "This message is not on this phone."
        !message.outgoing -> "From ${message.senderName}, ${texts.dayAndTime(message.createdAt)}."
        only != null -> "See when this message reached ${only.name}."
        else -> "See who this message has reached."
    }
    MessageInfoScreen(sub, message?.let { texts.bubble(it) }, only?.let { timeline(it, texts) }.orEmpty(), nav.back) {
        if (state.deliveries.size > 1) {
            Gap(42)
            Eyebrow("DELIVERY")
            Gap(13)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.deliveries.forEach { PersonRow(it.name, null, latest(it, texts)) }
            }
        }
        if (message != null) {
            Gap(29)
            if (message.outgoing && message.status.canRetry) {
                AppButton("↻  Retry message") { model.onAction(MessageInfoAction.Retry) }
                Gap(10)
            }
            AppButton("Delete from this phone", primary = false) { deleting = true }
        }
    }
    if (deleting) Confirm("Delete this message?", "It is deleted from this phone only.", "Delete", { deleting = false }) {
        model.onAction(MessageInfoAction.Delete)
        nav.back()
    }
}

private fun timeline(delivery: Delivery, texts: Texts) = listOfNotNull(
    delivery.readAt?.let { Triple("✓✓", "Read", texts.dayAndTime(it)) },
    delivery.deliveredAt?.let { Triple("✓✓", "Delivered", texts.dayAndTime(it)) },
    delivery.sentAt?.let { Triple("✓", "Sent", texts.dayAndTime(it)) },
)

private fun latest(delivery: Delivery, texts: Texts): String {
    val at = delivery.readAt ?: delivery.deliveredAt ?: delivery.sentAt
    val label = texts.status(delivery.status).label
    return if (at == null) label else "$label · ${texts.dayAndTime(at)}"
}

/** [question] is put in the message box once. */
@Composable
internal fun AiChatPage(question: String, nav: Nav) {
    val model = koinViewModel<AssistantViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    var filled by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!filled && question.isNotEmpty()) model.onAction(AssistantAction.DraftChanged(question))
        filled = true
    }
    WhileOnScreen("ai", { model.onAction(AssistantAction.ScreenShown) }, { model.onAction(AssistantAction.ScreenHidden) })

    val status = if (!state.configured) "Not set up" else if (state.reachable) "In range" else "Out of range"
    RippleScreen(
        { ChatHeader("Ripple AI", "✦  $status", null, nav.back, good = state.reachable) }, bottomGap = 9, fromBottom = true,
        bottom = {
            Column {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 6.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    Chip(if (state.webSearch) "Web search on" else "Web search off", state.webSearch) { model.onAction(AssistantAction.SetWebSearch(!state.webSearch)) }
                    if (state.configured) {
                        Chip("New topic") { model.onAction(AssistantAction.ClearContext) }
                        Chip("Check status") { model.onAction(AssistantAction.AskStatus) }
                    }
                }
                if (state.draftTooLong) TooLong()
                Composer(state.draft, "Ask a question", { model.onAction(AssistantAction.DraftChanged(it)) }) { model.onAction(AssistantAction.Send) }
            }
        },
    ) {
        Gap(17)
        if (state.hasOlderMessages) {
            AppButton("Show older messages", primary = false) { model.onAction(AssistantAction.LoadOlder) }
            Gap(18)
        }
        if (!state.configured) EmptyNote("The assistant is not set up yet, so questions cannot be sent.")
        else if (state.messages.isEmpty()) EmptyNote("Ask anything. Only the assistant sees it.")
        state.messages.forEach { message ->
            key(message.senderId.value, message.id) {
                val info = { nav.open(Page.MessageInfo, "${message.senderId.value}/${message.id}") }
                if (message.outgoing) ChatBubble(texts.bubble(message), info)
                else AiReply(message.body, "${texts.time(message.createdAt)} · Not sent to contacts", onClick = info)
                Gap(14)
            }
        }
        if (state.waiting) Eyebrow("WAITING FOR AN ANSWER")
        val failed = state.messages.lastOrNull { it.outgoing && it.status.canRetry }
        if (failed != null) AppButton("Retry failed question", primary = false) { model.onAction(AssistantAction.Retry(failed.id)) }
    }
}
