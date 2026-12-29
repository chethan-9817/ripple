package com.example.ripple.preview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ripple.ui.components.*
import com.example.ripple.ui.model.Bubble
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.model.Status
import com.example.ripple.ui.screens.*
import com.example.ripple.ui.theme.LocalRipple
import com.example.ripple.ui.theme.RippleTheme

internal enum class Route {
    Login, Name, Permissions, Home, Search, Chat, ChatSent, MessageInfo, FailedMessage, RetrySuccess, Person,
    GroupChat, GroupSent, CreatedSent, GroupInfo, CreateGroup, AiReply, MyQr, Scanner, ScanResult, Contacts,
    Settings, States, NoOne, RadioOff, Denied
}

/**
 * The Figma prototype with its sample people, to compare the app with the design. Nothing here is real.
 * The app itself is in ui/app and uses the same screens.
 *
 * A page is a [Route] and one value, such as "Chat/pajji".
 */
@Composable
internal fun DesignPreview(
    dark: Boolean,
    onDark: (Boolean) -> Unit,
    start: String = "Login/",
    startTab: Tab = Tab.Chats,
    backHandler: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) = RippleTheme(dark) {
    var stack by rememberSaveable { mutableStateOf(listOf(start)) }
    var tab by rememberSaveable { mutableStateOf(startTab) }
    var name by rememberSaveable { mutableStateOf(Sample.MY_NAME) }
    var query by rememberSaveable { mutableStateOf("") }
    var chatsBanner by rememberSaveable { mutableStateOf(true) }
    var chatBanner by rememberSaveable { mutableStateOf(true) }
    var groupName by rememberSaveable { mutableStateOf("Park Loop") }
    var groupMembers by rememberSaveable { mutableStateOf(listOf("pajji", "son")) }
    var createdName by rememberSaveable { mutableStateOf<String?>(null) }
    var createdMembers by rememberSaveable { mutableStateOf(listOf<String>()) }

    val home = "${Route.Home}/"
    val back: () -> Unit = { if (stack.size > 1) stack = stack.dropLast(1) }
    // Going to a page that is already open returns to it, so Back never walks in circles.
    val go: (Route, String) -> Unit = { route, value ->
        val page = "$route/$value"
        stack = if (page in stack) stack.take(stack.indexOf(page) + 1) else stack + page
    }
    val openTab: (Tab) -> Unit = {
        tab = it
        stack = listOf(home)
    }
    val openChat: (Person) -> Unit = { go(Route.Chat, it.id) }
    val created = createdName?.let { it to createdMembers.size + 1 }
    val frame = HomeFrame(openTab)
    val page = stack.last()
    val value = page.substringAfter('/')

    backHandler(stack.size > 1 || (page == home && tab != Tab.Chats)) { if (stack.size > 1) back() else openTab(Tab.Chats) }

    key(page, tab) {
        when (Route.valueOf(page.substringBefore('/'))) {
            Route.Login -> LoginScreen("Continue as Alex  →", "DEMO SIGN-IN  /  NO ACCOUNT NEEDED") { go(Route.Name, "") }
            Route.Name -> NameScreen(name, { name = it }, "Sample name for this prototype.", name.isNotBlank(), back) { go(Route.Permissions, "") }
            Route.Permissions -> PermissionsScreen(
                listOf(
                    Triple("⌁", "Bluetooth", "Connect to compatible devices nearby."),
                    Triple("◎", "Location", "Enable nearby discovery on this device."),
                ),
                back, { go(Route.Denied, "") },
            ) { openTab(Tab.Chats) }
            Route.Home -> when (tab) {
                Tab.Ai -> {
                    val ask = { go(Route.AiReply, "") }
                    AiScreen(frame, "Try a suggested prompt for a simulated reply. Nothing here is sent to your contacts.", ask, ask)
                }
                Tab.Groups -> GroupsScreen(
                    frame,
                    listOf(Person("weekend", "Weekend Crew", preview = "4 members · Mina: See you outside!")) +
                        listOfNotNull(created?.let { Person("created", it.first, preview = "${it.second} members · Local group") }),
                    { go(Route.CreateGroup, "") },
                ) { go(Route.GroupChat, it.id) }
                Tab.Chats -> {
                    val banner = @Composable { StatusBanner("Bluetooth on • Scanning nearby") { chatsBanner = false } }
                    ChatsScreen(frame, Sample.people, { go(Route.Search, "") }, openChat, banner = banner.takeIf { chatsBanner })
                }
                Tab.Nearby -> NearbyScreen(frame, Sample.people.take(3), 3, { go(Route.Person, it.id) }, openChat)
                Tab.Profile -> ProfileScreen(
                    frame, name, Sample.MY_HANDLE, Sample.myAvatar, "Appearance and state previews",
                    { go(Route.MyQr, "") }, { go(Route.Scanner, "") }, { go(Route.Contacts, "") }, { go(Route.Settings, "") },
                )
            }
            Route.Search -> {
                val found = if (query.isBlank()) emptyList() else Sample.people.filter { it.name.contains(query.trim(), ignoreCase = true) }
                SearchScreen(
                    if (query.isBlank()) "Search chats" else "Search results", "Search chats", query, { query = it },
                    if (query.isBlank()) "TRY A MOCK SEARCH" else if (found.size == 1) "1 MATCH" else "${found.size} MATCHES",
                    { if (query.isEmpty()) back() else query = "" },
                ) {
                    if (query.isBlank()) SymbolRow("⌕", "Pajji", "See the matching conversation") { query = "Pajji" }
                    else found.forEach { ConversationRow(it) { openChat(it) } }
                }
            }
            Route.Chat ->
                if (value == "pajji") PajjiChat(chatBanner, { chatBanner = false }, back, go)
                else PersonChat(Sample.person(value), back)
            Route.ChatSent -> PajjiSent(value, back, go)
            Route.MessageInfo -> MessageInfoScreen(
                "See when this message reached Pajji.", Sample.byTheStairs,
                listOf(Triple("✓✓", "Read", "Today at 09:35:24"), Triple("✓✓", "Delivered", "Today at 09:35:12"), Triple("✓", "Sent", "Today at 09:35:08")),
                back,
            )
            Route.FailedMessage -> FailedMessage(back, go)
            Route.RetrySuccess -> RetrySuccess(back, go)
            Route.Person -> {
                val person = Sample.person(value)
                NearbyPersonScreen(person, "Online · ${person.distance}", "Bluetooth · nearby discovery active", back, { openChat(person) })
            }
            Route.GroupChat -> GroupChat(created.takeIf { value == "created" }, null, back, go)
            Route.GroupSent -> GroupChat(null, value, back, go)
            Route.CreatedSent -> GroupChat(created, value, back, go)
            Route.GroupInfo -> {
                val members = if (value == "created") createdMembers else listOf("pajji", "mina", "son")
                GroupInfoScreen(
                    if (value == "created") createdName.orEmpty() else "Weekend Crew", "${members.size + 1} members · Created by $name",
                    listOf(Person("me", name, Sample.myAvatar, preview = "You · Admin")) + members.map { Sample.person(it).copy(preview = "Member") }, back,
                )
            }
            Route.CreateGroup -> CreateGroupScreen(
                groupName, { groupName = it }, listOf("pajji", "son", "mina").map(Sample::person), groupMembers.toSet(),
                { id -> groupMembers = if (id in groupMembers) groupMembers - id else groupMembers + id },
                groupName.isNotBlank() && groupMembers.isNotEmpty(), back,
            ) {
                createdName = groupName.trim()
                createdMembers = groupMembers
                tab = Tab.Groups
                stack = listOf(home, "${Route.GroupChat}/created")
            }
            Route.AiReply -> AiReplyPage(back)
            Route.MyQr -> MyQrScreen(name, Sample.MY_HANDLE, "Demo code", Sample.qr, back) { go(Route.Scanner, "") }
            Route.Scanner -> ScannerScreen("Camera preview · Simulation", "Simulate scan", back, { go(Route.ScanResult, "") }) {
                QrCode(Sample.qr, 174, 24, Modifier.offset(18.dp, 18.dp).alpha(0.18f))
            }
            Route.ScanResult -> ScanResultScreen(Sample.person("pajji"), "Contact recognized", back, { go(Route.Chat, "pajji") }) { go(Route.Contacts, "") }
            Route.Contacts -> ContactsScreen(Sample.people.take(5).map { it.copy(preview = "Ripple contact") }, back, openChat, { go(Route.Scanner, "") })
            Route.Settings -> SettingsScreen(dark, onDark, "Choose how Ripple looks in the prototype.", back) {
                Eyebrow("PROTOTYPE")
                Gap(10)
                SymbolRow("◎", "Preview states", "Explore discovery and message errors") { go(Route.States, "") }
            }
            Route.States -> States(back, go)
            Route.NoOne -> StateScreen(
                "Nearby", '◎', false, "No one in range", "Ripple is still listening. Move a little closer to other devices and scan again.",
                "Scan again", { openTab(Tab.Nearby) }, BACK, { go(Route.States, "") },
            )
            Route.RadioOff -> StateScreen(
                "Nearby", '⌁', true, "Bluetooth is off", "Turn on Bluetooth to discover and message nearby people.",
                "Turn on Bluetooth", { openTab(Tab.Nearby) }, BACK, { go(Route.States, "") },
            )
            Route.Denied -> StateScreen(
                "Permissions", '⊘', true, "Permission denied", "Allow Bluetooth and Location access so Ripple can discover people nearby.",
                "Review permissions", { go(Route.Permissions, "") }, BACK, { go(Route.States, "") },
            )
        }
    }
}

private const val BACK = "Back to preview states"
private const val TODAY = "TODAY  ·  LOCAL CONVERSATION"

@Composable
private fun PersonHeader(person: Person, onBack: () -> Unit, onInfo: (() -> Unit)?) =
    ChatHeader(person.name, "●  Online · ${person.distance}", person.avatar, onBack, onInfo)

/** The message box. Sending an empty box sends the suggestion. */
@Composable
private fun DemoComposer(suggestion: String, onSend: (String) -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    Composer(draft, suggestion, { draft = it }) { onSend(draft.trim().ifEmpty { suggestion }) }
}

@Composable
private fun PajjiChat(banner: Boolean, onDismiss: () -> Unit, onBack: () -> Unit, go: (Route, String) -> Unit) {
    val person = Sample.person("pajji")
    val openInfo = { go(Route.MessageInfo, "") }
    val openFailed = { go(Route.FailedMessage, "") }
    val connected = @Composable { StatusBanner("Connected to ${person.name} · ${person.distance}", onDismiss = onDismiss) }
    ChatScreen(
        { PersonHeader(person, onBack, openInfo) },
        listOf(ChatDay(TODAY, Sample.chat)),
        {
            when (it.status) {
                Status.Failed -> openFailed
                Status.Read -> openInfo
                else -> null
            }
        },
        { DemoComposer("I’m at the entrance.") { go(Route.ChatSent, it) } },
        gap = 2, fromBottom = false, banner = connected.takeIf { banner },
    ) {
        Gap(8)
        AppButton("Retry failed message", false, modifier = Modifier.align(Alignment.End).width(278.dp)) { go(Route.RetrySuccess, "") }
    }
}

@Composable
private fun PajjiSent(text: String, onBack: () -> Unit, go: (Route, String) -> Unit) {
    val person = Sample.person("pajji")
    RippleButtonScreen({ PersonHeader(person, onBack) { go(Route.MessageInfo, "") } }, "Back to conversation", onBack, primary = false) {
        Gap(2)
        StatusBanner("Connected to ${person.name} · ${person.distance}")
        Gap(19)
        Eyebrow(TODAY, color = LocalRipple.current.muted)
        Gap(12)
        Bubbles(listOf(Sample.eastEntrance, Sample.byTheStairs, Bubble(text, "09:42", Status.Sent)), 8)
    }
}

@Composable
private fun RetrySuccess(onBack: () -> Unit, go: (Route, String) -> Unit) {
    val r = LocalRipple.current
    val person = Sample.person("pajji")
    RippleScreen(
        { PersonHeader(person, onBack) { go(Route.MessageInfo, "") } }, bottomGap = 9,
        bottom = { DemoComposer("I’m at the entrance.") { go(Route.ChatSent, it) } },
    ) {
        Gap(2)
        StatusBanner("Reconnected to ${person.name}")
        Gap(19)
        Eyebrow(TODAY, color = r.muted)
        Gap(12)
        Bubbles(listOf(Sample.eastEntrance, Sample.failed.copy(time = "09:42", status = Status.Delivered)), 8)
        Gap(26)
        Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).box(r.mintWash, 14).padding(bottom = 2.dp), Alignment.Center) {
            T("✓  Message delivered after retry", 13, r.mint, FontWeight.SemiBold)
        }
    }
}

/** The short chats with everyone except Pajji. */
@Composable
private fun PersonChat(person: Person, onBack: () -> Unit) =
    RippleButtonScreen({ PersonHeader(person, onBack, null) }, "Back to conversations", onBack, primary = false) {
        Gap(2)
        StatusBanner("Connected · ${person.distance}")
        Gap(20)
        Eyebrow(TODAY, color = LocalRipple.current.muted)
        Gap(14)
        Bubbles(listOf(Bubble(person.preview, "09:32"), Bubble("Thanks for the update.", "09:34", Status.Read)), 8)
    }

@Composable
private fun FailedMessage(onBack: () -> Unit, go: (Route, String) -> Unit) = RippleScreen(
    { PersonHeader(Sample.person("pajji"), onBack) { go(Route.MessageInfo, "") } },
) {
    Gap(5)
    PageTitle("DELIVERY STATE", "Message failed", "Pajji moved out of range before Ripple could deliver this message.")
    Gap(13)
    ChatBubble(Sample.failed)
    Gap(29)
    AppButton("↻  Retry message") { go(Route.RetrySuccess, "") }
    Gap(10)
    AppButton("Back to chat", primary = false) { go(Route.Chat, "pajji") }
}

/** [created] is null for Weekend Crew. [sent] is the message that was just sent, or null for the normal chat. */
@Composable
private fun GroupChat(created: Pair<String, Int>?, sent: String?, onBack: () -> Unit, go: (Route, String) -> Unit) {
    val id = if (created == null) "weekend" else "created"
    val header = @Composable { ChatHeader(created?.first ?: "Weekend Crew", "●  Local group", null, onBack, { go(Route.GroupInfo, id) }) }
    val body: @Composable ColumnScope.() -> Unit = {
        Gap(2)
        StatusBanner(if (created == null) "Local group · 4 members" else "${created.first} is ready")
        Gap(22)
        Eyebrow("TODAY  ·  GROUP CHAT", color = LocalRipple.current.muted)
        if (created == null) {
            Gap(13)
            Eyebrow("MINA PARK")
            Gap(6)
            Bubbles(listOf(Bubble("I’m by the east entrance.", "09:32"), Bubble("Perfect. Be there in five.", "09:35", Status.Read)), 9)
            Gap(18)
            Eyebrow("PAJJI")
            Gap(7)
            ChatBubble(Bubble("See you outside!", "09:38"))
            if (sent != null) Gap(13)
        } else {
            Gap(16)
            ChatBubble(Bubble("${created.first} is live!", "09:41", Status.Sent))
            Gap(27)
            SymbolRow("✳", "Group info", "See who’s in ${created.first}") { go(Route.GroupInfo, id) }
            if (sent != null) Gap(27)
        }
        if (sent != null) ChatBubble(Bubble(sent, "09:42", Status.Sent))
    }
    if (sent != null) {
        RippleButtonScreen(header, "Back to group chat", onBack, primary = false, body = body)
    } else {
        val next = if (created == null) Route.GroupSent else Route.CreatedSent
        RippleScreen(header, bottomGap = 9, body = body, bottom = {
            DemoComposer(if (created == null) "On my way!" else "See you at the park!") { go(next, it) }
        })
    }
}

@Composable
private fun AiReplyPage(onBack: () -> Unit) = RippleScreen({ ChatHeader("Ripple AI", "✦  Demo assistant", null, onBack) }) {
    Gap(18)
    Eyebrow("SIMULATED RESPONSE")
    Gap(18)
    ChatBubble(Bubble("Draft a meetup message.", "09:41", Status.Sent))
    Gap(22)
    AiReply("“Hey! I’m by the east entrance near the coffee cart. Want to meet here in five?”", "Sample response · Not sent to contacts", 178)
    Gap(26)
    AppButton("Back to AI+", primary = false, onClick = onBack)
}

@Composable
private fun States(onBack: () -> Unit, go: (Route, String) -> Unit) = RippleScreen({ BackHeader("Preview states", onBack) }) {
    Gap(5)
    PageTitle("PROTOTYPE LAB", "Preview states", "Jump to a simulated state to test what happens next.")
    Gap(12)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SymbolRow("◎", "No one in range", "Discovery returns no peers") { go(Route.NoOne, "") }
        SymbolRow("⌁", "Radio off", "Bluetooth is disabled") { go(Route.RadioOff, "") }
        SymbolRow("⊘", "Permission denied", "Nearby access is blocked") { go(Route.Denied, "") }
        SymbolRow("!", "Failed message", "A message needs a retry") { go(Route.FailedMessage, "") }
    }
}
