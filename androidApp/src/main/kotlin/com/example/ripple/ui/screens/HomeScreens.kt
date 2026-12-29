package com.example.ripple.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.components.*
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.theme.LocalRipple

/** What every home tab shows around its content. */
class HomeFrame(val onTab: (Tab) -> Unit, val status: String = "Nearby on", val bad: Boolean = false, val unread: Set<Tab> = emptySet())

@Composable
private fun HomeScreen(tab: Tab, frame: HomeFrame, body: @Composable ColumnScope.() -> Unit) =
    RippleScreen({ HomeHeader(frame.status, frame.bad) }, headerGap = 17, bottom = { TabBar(tab, frame.unread, frame.onTab) }) {
        Gap(4)
        body()
    }

@Composable
fun ChatsScreen(
    frame: HomeFrame, chats: List<Person>, onSearch: () -> Unit, onOpen: (Person) -> Unit,
    requests: Int = 0, onRequests: () -> Unit = {}, banner: (@Composable () -> Unit)? = null,
) = HomeScreen(Tab.Chats, frame) {
    PageTitle("01 / INBOX", "Chats", "Pick up where you left off.", 36)
    Gap(10)
    SearchBar("", null, onClick = onSearch)
    if (banner != null) {
        Gap(11)
        banner()
        Gap(21)
    } else {
        Gap(26)
    }
    if (requests > 0) {
        SymbolRow("✦", "Message requests", if (requests == 1) "1 person wants to write to you" else "$requests people want to write to you", onRequests)
        Gap(21)
    }
    Row(Modifier.fillMaxWidth().padding(start = 1.dp, end = 13.dp)) {
        Eyebrow("RECENT CONVERSATIONS", Modifier.weight(1f).padding(top = 1.dp))
        T(if (chats.size == 1) "1 chat" else "${chats.size} chats", 10, LocalRipple.current.muted)
    }
    Gap(8)
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        chats.forEach { ConversationRow(it) { onOpen(it) } }
        if (chats.isEmpty()) EmptyNote("No chats yet. Open Nearby to find someone.")
    }
}

@Composable
fun NearbyScreen(
    frame: HomeFrame, peers: List<Person>, inRange: Int, onOpen: (Person) -> Unit, onMessage: (Person) -> Unit, onScan: () -> Unit = {},
    /** Shown instead of the list when nobody can be found. */
    problem: (@Composable ColumnScope.() -> Unit)? = null,
) = HomeScreen(Tab.Nearby, frame) {
    PageTitle("02 / DISCOVER", "Nearby", "See who’s within reach.", 36)
    if (problem != null) {
        Gap(34)
        problem()
        return@HomeScreen
    }
    Gap(11)
    Radar(inRange, frame, onScan)
    Gap(21)
    Eyebrow("PEERS IN RANGE")
    Gap(8)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        peers.forEach { PeerCard(it, { onOpen(it) }, { onMessage(it) }) }
    }
}

@Composable
private fun Radar(inRange: Int, frame: HomeFrame, onScan: () -> Unit) {
    val r = LocalRipple.current
    Box(Modifier.fillMaxWidth().height(185.dp).panel(26, onScan)) {
        Box(Modifier.fillMaxWidth().wrapContentWidth(unbounded = true).size(350.dp, 185.dp)) {
            Canvas(Modifier.size(350.dp, 185.dp)) {
                val center = Offset(175.dp.toPx(), 91.dp.toPx())
                listOf(34.5f, 52f, 69.5f).forEach { drawCircle(r.line, (it - 0.5f).dp.toPx(), center, style = Stroke(1.dp.toPx())) }
                drawCircle(r.wash, 17.dp.toPx(), center)
                drawCircle(r.accent, 16.5.dp.toPx(), center, style = Stroke(1.dp.toPx()))
                listOf(Triple(215f, 55f, 4f), Triple(128.5f, 106.5f, 3.5f), Triple(226f, 116f, 3f)).take(inRange).forEach { (x, y, radius) ->
                    drawCircle(r.mint, radius.dp.toPx(), Offset(x.dp.toPx(), y.dp.toPx()))
                }
            }
            Symbol('⌁', 26, r.accent, Modifier.offset(167.dp, 75.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 15.dp).size(105.dp, 24.dp).box(if (frame.bad) r.badWash else r.mintWash, 13), Alignment.TopCenter) {
            T(if (frame.bad) "●  Stopped" else "●  Discovering", 10, if (frame.bad) r.bad else r.mint, FontWeight.SemiBold, Modifier.padding(top = 5.dp))
        }
        T(if (inRange == 1) "1 peer in range" else "$inRange peers in range", 11, r.muted, modifier = Modifier.padding(start = 14.dp, top = 155.dp))
    }
}

@Composable
private fun PeerCard(person: Person, onOpen: () -> Unit, onMessage: () -> Unit) {
    val r = LocalRipple.current
    Row(Modifier.fillMaxWidth().heightIn(min = 67.dp).panel(21, onOpen).padding(start = 11.dp, end = 12.dp)) {
        Box(Modifier.padding(top = 11.dp)) { Portrait(person.name, person.avatar, 45.dp, 15) }
        Column(Modifier.weight(1f).padding(start = 9.dp, top = 12.dp, end = 8.dp), Arrangement.spacedBy(4.dp)) {
            T(person.name, 15, weight = FontWeight.Bold)
            Box(Modifier.widthIn(min = 77.dp).height(21.dp).box(if (person.near) r.mintWash else r.wash, 10).padding(horizontal = 8.dp), Alignment.TopCenter) {
                T(person.distance, 10, if (person.near) r.mint else r.muted, FontWeight.SemiBold, Modifier.padding(top = 4.dp))
            }
        }
        Box(Modifier.padding(top = 16.dp).size(89.dp, 34.dp).box(r.wash, 12, onClick = onMessage), Alignment.TopCenter) {
            T("Message", 12, r.accent, FontWeight.SemiBold, Modifier.padding(top = 9.dp))
        }
    }
}

@Composable
fun GroupsScreen(frame: HomeFrame, groups: List<Person>, onCreate: () -> Unit, onOpen: (Person) -> Unit) = HomeScreen(Tab.Groups, frame) {
    PageTitle("03 / TOGETHER", "Groups", "Make plans with the people around you.", 36)
    Gap(13)
    AppButton("＋  Create group") { onCreate() }
    Gap(25)
    Eyebrow("YOUR GROUPS")
    Gap(9)
    Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
        groups.forEachIndexed { i, group -> SymbolRow(if (i % 2 == 0) "✳" else "◉", group.name, group.preview) { onOpen(group) } }
        if (groups.isEmpty()) EmptyNote("No groups yet. Create one with your contacts.")
    }
}

@Composable
fun AiScreen(frame: HomeFrame, note: String, onPrompt: () -> Unit, onAsk: () -> Unit) = HomeScreen(Tab.Ai, frame) {
    val r = LocalRipple.current
    PageTitle("04 / ASSISTANT", "Ripple AI", "A little help finding the right words.", 36)
    Gap(17)
    Column(Modifier.fillMaxWidth().heightIn(min = 159.dp).panel(25).padding(16.dp)) {
        Box(Modifier.size(43.dp).box(r.wash, 14)) { Symbol('✦', 23, r.accent, Modifier.offset(11.dp, 7.dp)) }
        Gap(14)
        T("How can I help?", 20, weight = FontWeight.Bold)
        Gap(6)
        T(note, 13, r.muted, FontWeight.Normal, Modifier.width(312.dp), maxLines = 4)
    }
    Gap(26)
    Eyebrow("SUGGESTED PROMPT")
    Gap(10)
    SymbolRow("✦", "Draft a meetup message", "Suggest a short, friendly opener", onPrompt)
    Gap(17)
    AppButton("Ask Ripple AI  ↑", primary = false, onClick = onAsk)
}

@Composable
fun ProfileScreen(
    frame: HomeFrame, name: String, handle: String, avatar: Int?, settingsNote: String,
    onQr: () -> Unit, onScan: () -> Unit, onContacts: () -> Unit, onSettings: () -> Unit, onCard: (() -> Unit)? = null,
) = HomeScreen(Tab.Profile, frame) {
    val r = LocalRipple.current
    PageTitle("05 / YOUR SPACE", "Profile", "Manage how people find you on Ripple.", 36)
    Gap(12)
    Row(Modifier.fillMaxWidth().heightIn(min = 107.dp).panel(21, onCard).padding(start = 14.dp, end = 14.dp)) {
        Box(Modifier.padding(top = 17.dp)) { Portrait(name, avatar, 72.dp, 24) }
        Column(Modifier.padding(start = 15.dp, top = 22.dp, bottom = 14.dp)) {
            T(name, 21, weight = FontWeight.Bold)
            Gap(4)
            T(handle, 13, r.muted, modifier = Modifier.padding(start = 1.dp))
            Gap(6)
            T(if (frame.bad) "●  Not visible" else "●  Visible nearby", 11, if (frame.bad) r.bad else r.mint, FontWeight.SemiBold, Modifier.padding(start = 1.dp))
        }
    }
    Gap(26)
    Eyebrow("YOUR RIPPLE")
    Gap(11)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SymbolRow("▦", "My QR code", "Share your Ripple contact", onQr)
        SymbolRow("⌗", "QR scanner", "Add someone by scanning", onScan)
        SymbolRow("♙", "Contacts", "Browse your saved people", onContacts)
        SymbolRow("⚙", "Settings", settingsNote, onSettings)
    }
}
