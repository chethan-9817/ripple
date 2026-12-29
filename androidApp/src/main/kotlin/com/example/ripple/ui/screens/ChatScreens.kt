package com.example.ripple.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.components.*
import com.example.ripple.ui.model.Bubble
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.theme.LocalRipple

/** The messages of one day, under a label such as "TODAY". */
class ChatDay(val label: String, val bubbles: List<Bubble>)

/**
 * A personal or group chat. [top] comes before the messages, [end] after them, and [bottom] is the message box.
 * [gap] is the space between two messages.
 */
@Composable
fun ChatScreen(
    header: @Composable () -> Unit,
    days: List<ChatDay>,
    onBubble: (Bubble) -> (() -> Unit)?,
    bottom: @Composable () -> Unit,
    gap: Int = 8,
    fromBottom: Boolean = true,
    banner: (@Composable () -> Unit)? = null,
    top: @Composable ColumnScope.() -> Unit = {},
    end: @Composable ColumnScope.() -> Unit = {},
) = RippleScreen(header, bottomGap = 9, fromBottom = fromBottom, bottom = bottom) {
    if (banner != null) {
        Gap(2)
        banner()
        Gap(18)
    } else {
        Gap(17)
    }
    top()
    days.forEachIndexed { index, day ->
        if (index > 0) Gap(22)
        Eyebrow(day.label, color = LocalRipple.current.muted)
        Gap(10)
        Thread(day.bubbles, gap, onBubble)
    }
    end()
}

/** Messages below each other. In a group, the sender's name comes above their first message. */
@Composable
private fun Thread(bubbles: List<Bubble>, gap: Int, onBubble: (Bubble) -> (() -> Unit)?) =
    bubbles.forEachIndexed { index, bubble ->
        val newSender = bubble.sender != null && bubble.sender != bubbles.getOrNull(index - 1)?.sender
        key(bubble.senderId, bubble.id, index.takeIf { bubble.id.isEmpty() }) {
            if (index > 0) Gap(if (newSender) 18 else gap)
            if (newSender) {
                Eyebrow(bubble.sender.orEmpty().uppercase())
                Gap(7)
            }
            ChatBubble(bubble, onBubble(bubble))
        }
    }

/** [timeline] has a symbol, a title and a time per step. */
@Composable
fun MessageInfoScreen(
    sub: String, bubble: Bubble?, timeline: List<Triple<String, String, String>>, onBack: () -> Unit,
    more: @Composable ColumnScope.() -> Unit = {},
) = RippleScreen({ BackHeader("Message info", onBack) }) {
    Gap(5)
    PageTitle("DELIVERY DETAILS", "Message info", sub)
    Gap(28)
    if (bubble != null) ChatBubble(bubble)
    if (timeline.isNotEmpty()) {
        Gap(42)
        Eyebrow("DELIVERY TIMELINE", Modifier.padding(start = 1.dp))
        Gap(13)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            timeline.forEach { (symbol, title, time) -> SymbolRow(symbol, title, time) }
        }
    }
    more()
}

/** [members] have their role as preview. [onMember] says what a tap does, if anything. */
@Composable
fun GroupInfoScreen(
    name: String, sub: String, members: List<Person>, onBack: () -> Unit,
    banner: (@Composable () -> Unit)? = null, onMember: (Person) -> (() -> Unit)? = { null },
    more: @Composable ColumnScope.() -> Unit = {},
) = RippleScreen({ BackHeader("Group info", onBack) }) {
    if (banner != null) {
        banner()
        Gap(14)
    }
    Gap(5)
    PageTitle("LOCAL GROUP", name, sub)
    Gap(24)
    Eyebrow("MEMBERS")
    Gap(13)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        members.forEach {
            val tap = onMember(it)
            PersonRow(it.name, it.avatar, it.preview, arrow = tap != null, onClick = tap)
        }
    }
    more()
}

@Composable
fun CreateGroupScreen(
    name: String, onName: (String) -> Unit, people: List<Person>, selected: Set<String>, onToggle: (String) -> Unit,
    enabled: Boolean, onBack: () -> Unit, onCreate: () -> Unit,
) = RippleButtonScreen(
    { BackHeader("Create group", onBack) }, "Create ${name.trim().ifEmpty { "group" }}  →", onCreate, enabled = enabled,
) {
    Gap(5)
    PageTitle("NEW LOCAL GROUP", "Create a group", "Start a conversation with nearby contacts.")
    Gap(21)
    Eyebrow("GROUP NAME")
    Gap(10)
    NameField("Group name", name, 15, 53) { onName(it.take(50)) }
    Gap(32)
    Eyebrow("MEMBERS  ·  ${selected.size} SELECTED")
    Gap(12)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        people.forEach {
            val state = if (it.id in selected) "Selected" else "Not selected"
            PersonRow(it.name, it.avatar, if (it.distance.isEmpty()) state else "${it.distance} · $state") { onToggle(it.id) }
        }
        if (people.isEmpty()) EmptyNote("You have no contacts yet. Add someone from Nearby first.")
    }
}
