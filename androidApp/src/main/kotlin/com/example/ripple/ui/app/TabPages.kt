package com.example.ripple.ui.app

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.model.CertificateState
import com.example.ripple.model.Conversation
import com.example.ripple.model.PeerId
import com.example.ripple.model.RadioBanner
import com.example.ripple.model.Reachability
import com.example.ripple.ui.assistant.AssistantViewModel
import com.example.ripple.ui.chats.ChatsAction
import com.example.ripple.ui.chats.ChatsViewModel
import com.example.ripple.ui.components.ConversationRow
import com.example.ripple.ui.components.EmptyNote
import com.example.ripple.ui.components.StatusBanner
import com.example.ripple.ui.groups.GroupsViewModel
import com.example.ripple.ui.home.HomeUiState
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.nearby.NearbyAction
import com.example.ripple.ui.nearby.NearbyViewModel
import com.example.ripple.ui.profile.ProfileAction
import com.example.ripple.ui.profile.ProfileViewModel
import com.example.ripple.ui.screens.AiScreen
import com.example.ripple.ui.screens.ChatsScreen
import com.example.ripple.ui.screens.GroupsScreen
import com.example.ripple.ui.screens.HomeFrame
import com.example.ripple.ui.screens.NearbyScreen
import com.example.ripple.ui.screens.ProfileScreen
import com.example.ripple.ui.screens.SearchScreen
import com.example.ripple.ui.screens.StateBody

private const val FIRST_QUESTION = "Draft a meetup message."

@Composable
internal fun ChatsTab(frame: HomeFrame, home: HomeUiState, nav: Nav) {
    val chats by koinViewModel<ChatsViewModel>().state.collectAsStateWithLifecycle()
    val nearby by koinViewModel<NearbyViewModel>().state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    var dismissed by rememberSaveable { mutableStateOf(false) }
    // Only people who can be reached now get a label. The others would all say "last seen".
    val distances = nearby.peers.filter { it.reachability != Reachability.UNKNOWN }
        .associate { it.peerId.value to texts.distance(it.reachability, it.hops, it.lastSeen) }
    val problem = when {
        home.banner == RadioBanner.RADIO_OFF -> "Bluetooth is off. Open Nearby to fix it."
        home.banner == RadioBanner.PERMISSION_REQUIRED -> "Ripple needs permission. Open Nearby to allow it."
        home.banner == RadioBanner.UNSUPPORTED -> "Nearby messaging is not available on this phone."
        home.certificate == CertificateState.EXPIRED -> "Your sign-in has expired. Connect to the internet to renew it."
        home.certificate == CertificateState.RENEW_SOON -> "Your sign-in expires soon. Connect to the internet to renew it."
        else -> null
    }
    val banner: (@Composable () -> Unit)? = when {
        problem != null -> ({ StatusBanner(problem, bad = true) })
        !dismissed -> ({ StatusBanner("Bluetooth on • Scanning nearby") { dismissed = true } })
        else -> null
    }
    ChatsScreen(
        frame, chats.conversations.map { texts.chat(it, distances[it.targetId].orEmpty()) },
        { nav.open(Page.Search) }, { nav.open(Page.Chat, it.id) },
        chats.requestCount, { nav.open(Page.Requests) }, banner,
    )
}

@Composable
internal fun SearchPage(nav: Nav) {
    val model = koinViewModel<ChatsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    val count = state.conversations.size
    SearchScreen(
        if (state.query.isBlank()) "Search chats" else "Search results", "Search chats",
        state.query, { model.onAction(ChatsAction.QueryChanged(it)) },
        if (state.query.isBlank()) "ALL CHATS" else if (count == 1) "1 MATCH" else "$count MATCHES", nav.back,
    ) {
        state.conversations.forEach { ConversationRow(texts.chat(it)) { nav.open(Page.Chat, it.id) } }
        if (count == 0 && !state.loading) EmptyNote("No chats found.")
    }
}

@Composable
internal fun NearbyTab(frame: HomeFrame, nav: Nav) {
    val model = koinViewModel<NearbyViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val texts = rememberTexts()
    val refresh = { model.onAction(NearbyAction.Refresh) }
    LaunchedEffect(Unit) { refresh() }
    NearbyScreen(
        frame,
        state.peers.map { Person(it.peerId.value, it.name, distance = texts.distance(it.reachability, it.hops, it.lastSeen), near = it.reachability != Reachability.UNKNOWN) },
        state.peers.count { it.reachability != Reachability.UNKNOWN },
        { nav.open(Page.Person, it.id) }, { nav.chatWith(PeerId(it.id)) }, refresh,
        nearbyProblem(state.banner, state.peers.isEmpty() && !state.refreshing, refresh),
    )
}

/** What to show when nobody can be found, or null when people can be listed. */
@Composable
private fun nearbyProblem(banner: RadioBanner, nobody: Boolean, refresh: () -> Unit): (@Composable ColumnScope.() -> Unit)? {
    val context = LocalContext.current
    val askForMesh = rememberAskForMesh()
    return when {
        banner == RadioBanner.PERMISSION_REQUIRED -> ({
            StateBody('⊘', true, "Permission denied", "Allow the permissions Ripple asks for so it can discover people nearby.", "Review permissions", askForMesh)
        })
        banner == RadioBanner.RADIO_OFF -> ({
            StateBody('⌁', true, "Bluetooth is off", "Turn on Bluetooth to discover and message nearby people.", "Turn on Bluetooth") {
                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
        })
        banner == RadioBanner.UNSUPPORTED -> ({
            StateBody('⊘', true, "Not available", "Nearby messaging does not work on this phone.", "Try again", refresh)
        })
        nobody -> ({
            StateBody('◎', false, "No one in range", "Ripple is still listening. Move a little closer to other devices and scan again.", "Scan again", refresh)
        })
        else -> null
    }
}

@Composable
internal fun GroupsTab(frame: HomeFrame, nav: Nav) {
    val state by koinViewModel<GroupsViewModel>().state.collectAsStateWithLifecycle()
    GroupsScreen(frame, state.groups.map(::groupRow), { nav.open(Page.NewGroup) }) { nav.open(Page.Chat, it.id) }
}

private fun groupRow(group: Conversation): Person {
    val text = when {
        group.draft.isNotBlank() -> "Draft: ${group.draft}"
        else -> group.lastMessage ?: "Local group"
    }
    return Person(group.id, group.title, preview = if (group.unreadCount > 0) "${group.unreadCount} new · $text" else text)
}

@Composable
internal fun AiTab(frame: HomeFrame, nav: Nav) {
    val state by koinViewModel<AssistantViewModel>().state.collectAsStateWithLifecycle()
    val note = when {
        !state.configured -> "The assistant is not set up yet. It runs on a computer near you, without internet."
        state.reachable -> "The assistant is in range. Your questions are not sent to your contacts."
        else -> "The assistant is out of range. Questions wait until it is near. They are not sent to your contacts."
    }
    AiScreen(frame, note, { nav.open(Page.AiChat, FIRST_QUESTION) }) { nav.open(Page.AiChat) }
}

@Composable
internal fun ProfileTab(frame: HomeFrame, nav: Nav) {
    val model = koinViewModel<ProfileViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf(false) }
    ProfileScreen(
        frame, state.displayName, state.peerId?.let { "Ripple ID ${it.shortId()}" }.orEmpty(), null, "Appearance, privacy and data",
        { nav.open(Page.MyQr) }, { nav.open(Page.Scan) }, { nav.open(Page.Contacts) }, { nav.open(Page.Settings) }, { editing = true },
    )
    if (editing) EditName("Your name", state.displayName, { editing = false }) { model.onAction(ProfileAction.SaveName(it)) }
}
