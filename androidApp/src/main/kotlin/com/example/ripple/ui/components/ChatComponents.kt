package com.example.ripple.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.model.Bubble
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.model.Status
import com.example.ripple.ui.theme.LocalRipple

@Composable
fun ConversationRow(person: Person, onClick: () -> Unit) {
    val r = LocalRipple.current
    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp).panel(21, onClick).padding(start = 11.dp, end = 13.dp)) {
        Box(Modifier.padding(top = 12.dp)) { Portrait(person.name, person.avatar, 46.dp, 16) }
        Column(Modifier.weight(1f).padding(start = 11.dp, top = 11.dp, bottom = 12.dp)) {
            T(person.name, 15, weight = FontWeight.Bold)
            Gap(6)
            Row {
                T(person.preview, 12, r.muted, modifier = Modifier.weight(1f).padding(end = 4.dp))
                Box(Modifier.width(30.dp)) {
                    person.status?.let { SymbolText(it.mark, 11, r.accent, FontWeight.SemiBold, Modifier.semantics { contentDescription = it.label }) }
                }
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            T(person.time, 10, r.muted, modifier = Modifier.padding(top = 11.dp, end = 1.dp))
            Gap(8)
            val badge = if (person.unread > 0) "${person.unread} new" else person.distance
            if (badge.isNotEmpty()) Box(Modifier.widthIn(min = 68.dp).height(23.dp).box(if (person.unread > 0) r.primary else r.wash, 10).padding(horizontal = 7.dp), Alignment.TopCenter) {
                T(badge, 9, if (person.unread > 0) r.onPrimary else r.accent, FontWeight.SemiBold, Modifier.padding(top = 5.dp))
            }
        }
    }
}

@Composable
fun ChatBubble(bubble: Bubble, onClick: (() -> Unit)? = null) {
    val r = LocalRipple.current
    val fill = when {
        bubble.status == Status.Failed -> r.badWash
        bubble.mine -> r.wash
        else -> r.panel
    }
    Box(Modifier.fillMaxWidth(), if (bubble.mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Column(Modifier.width(278.dp).box(fill, 17, null, onClick).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp)) {
            T(bubble.text, 13, maxLines = Int.MAX_VALUE)
            Gap(7)
            Row {
                T(bubble.time, 10, r.muted, modifier = Modifier.padding(top = 1.dp))
                Spacer(Modifier.weight(1f))
                bubble.status?.let {
                    val color = when (it) {
                        Status.Read, Status.Sent -> r.accent
                        Status.Failed, Status.NotSent -> r.bad
                        else -> r.muted
                    }
                    val end = when (it) { Status.Waiting -> 3; Status.NotSent -> 2; else -> 0 }
                    SymbolText("${it.mark}  ${it.label}", 10, color, FontWeight.SemiBold, Modifier.padding(end = end.dp))
                }
            }
        }
    }
}

/** [gap] is the space between two messages. [onClick] says what a tap on a message does, if anything. */
@Composable
fun Bubbles(bubbles: List<Bubble>, gap: Int, onClick: (Bubble) -> (() -> Unit)? = { null }) =
    Column(verticalArrangement = Arrangement.spacedBy(gap.dp)) { bubbles.forEach { ChatBubble(it, onClick(it)) } }

@Composable
fun SearchBar(text: String, onText: ((String) -> Unit)?, hint: String = "Search chats", onClick: (() -> Unit)? = null) {
    val r = LocalRipple.current
    Box(Modifier.fillMaxWidth().heightIn(min = 49.dp).panel(17, onClick)) {
        Box(Modifier.padding(start = 15.dp, top = 16.dp).size(12.dp).ring(r.accent))
        // The handle: a short bar turned by 45 degrees.
        Box(Modifier.padding(start = 23.dp, top = 28.9.dp).size(7.dp, 1.8.dp).rotate(45f).box(r.accent, 1))
        Box(Modifier.fillMaxWidth().padding(start = 42.dp, end = 15.dp, top = 14.dp, bottom = 14.dp)) {
            if (text.isEmpty()) T(hint, 14, r.muted)
            if (onText != null) BasicTextField(
                text, onText, Modifier.fillMaxWidth().semantics { contentDescription = hint },
                textStyle = rippleText(14, r.ink, FontWeight.Medium), singleLine = true, cursorBrush = SolidColor(r.accent),
            )
        }
    }
}

/** The message box. An empty box shows [suggestion]. */
@Composable
fun Composer(draft: String, suggestion: String, onDraft: (String) -> Unit, onSend: () -> Unit) {
    val r = LocalRipple.current
    Row(
        Modifier.padding(start = 12.dp, end = 12.dp, top = 5.dp).fillMaxWidth().heightIn(min = 65.dp).panel(22)
            .padding(start = 11.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(Modifier.weight(1f).heightIn(min = 49.dp).box(r.base, 14).padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 14.dp)) {
            if (draft.isEmpty()) T(suggestion, 13, r.muted)
            BasicTextField(
                draft, onDraft, Modifier.fillMaxWidth().semantics { contentDescription = "Message" },
                textStyle = rippleText(13, r.ink, FontWeight.Medium), maxLines = 4, cursorBrush = SolidColor(r.accent),
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(53.dp, 49.dp).box(r.primary, 15, onClick = onSend).semantics { contentDescription = "Send" }, Alignment.TopCenter) {
            T("↑", 23, r.onPrimary, FontWeight.Bold, Modifier.padding(top = 9.dp))
        }
    }
}

/** A large text box, used for names. */
@Composable
fun NameField(label: String, text: String, size: Int, minHeight: Int, onText: (String) -> Unit) {
    val r = LocalRipple.current
    Box(Modifier.fillMaxWidth().heightIn(min = minHeight.dp).panel(21).padding(horizontal = if (size == 16) 16.dp else 15.dp), Alignment.CenterStart) {
        BasicTextField(
            text, onText, Modifier.fillMaxWidth().padding(bottom = 2.dp).semantics { contentDescription = label },
            textStyle = rippleText(size, r.ink, FontWeight.SemiBold), singleLine = true, cursorBrush = SolidColor(r.accent),
        )
    }
}
