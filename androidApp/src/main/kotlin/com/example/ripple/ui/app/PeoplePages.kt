package com.example.ripple.ui.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.model.Contact
import com.example.ripple.model.Conversation
import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.model.ScanResult
import com.example.ripple.notification.BatteryOptimization
import com.example.ripple.ui.chats.ChatsAction
import com.example.ripple.ui.chats.ChatsViewModel
import com.example.ripple.ui.components.Eyebrow
import com.example.ripple.ui.components.Gap
import com.example.ripple.ui.components.PersonRow
import com.example.ripple.ui.components.StatusBanner
import com.example.ripple.ui.components.SwitchRow
import com.example.ripple.ui.components.SymbolRow
import com.example.ripple.ui.contacts.ContactsViewModel
import com.example.ripple.ui.groupcreate.CreateGroupAction
import com.example.ripple.ui.groupcreate.CreateGroupViewModel
import com.example.ripple.ui.groupinfo.GroupInfoAction
import com.example.ripple.ui.groupinfo.GroupInfoViewModel
import com.example.ripple.ui.groups.GroupsAction
import com.example.ripple.ui.groups.GroupsViewModel
import com.example.ripple.ui.model.Person
import com.example.ripple.ui.peer.PeerDetailsAction
import com.example.ripple.ui.peer.PeerDetailsViewModel
import com.example.ripple.ui.profile.ProfileViewModel
import com.example.ripple.ui.requests.RequestsViewModel
import com.example.ripple.ui.scanner.ScannerAction
import com.example.ripple.ui.scanner.ScannerViewModel
import com.example.ripple.ui.screens.ContactsScreen
import com.example.ripple.ui.screens.CreateGroupScreen
import com.example.ripple.ui.screens.GroupInfoScreen
import com.example.ripple.ui.screens.MyQrScreen
import com.example.ripple.ui.screens.NearbyPersonScreen
import com.example.ripple.ui.screens.ScanResultScreen
import com.example.ripple.ui.screens.ScannerScreen
import com.example.ripple.ui.screens.SettingsScreen
import com.example.ripple.ui.screens.StateScreen
import com.example.ripple.ui.settings.SettingsAction
import com.example.ripple.ui.settings.SettingsViewModel

private val rows = Arrangement.spacedBy(10.dp)

private fun person(contact: Contact, preview: String) = Person(contact.peerId.value, contact.displayName, preview = preview)

private fun contactLabel(contact: Contact): String = when {
    contact.blocked -> "Blocked"
    contact.verified -> "Verified contact"
    else -> "Ripple contact"
}

@Composable
internal fun ContactsPage(nav: Nav) {
    val state by koinViewModel<ContactsViewModel>().state.collectAsStateWithLifecycle()
    ContactsScreen(
        state.contacts.map { person(it, contactLabel(it)) }, nav.back, { nav.chatWith(PeerId(it.id)) }, { nav.open(Page.Scan) },
    )
}

@Composable
internal fun RequestsPage(nav: Nav) {
    val state by koinViewModel<RequestsViewModel>().state.collectAsStateWithLifecycle()
    ContactsScreen(
        state.requests.map { person(it, "Read, then accept or block") }, nav.back, { nav.chatWith(PeerId(it.id)) }, null,
        "Message requests", "NEW PEOPLE", "People who are not in your contacts wrote to you.", "No requests.",
    )
}

private enum class PersonDialog { RENAME, BLOCK, DELETE_CONTACT, DELETE_CHAT }

@Composable
internal fun PersonPage(peerId: String, nav: Nav) {
    val model = koinViewModel<PeerDetailsViewModel>(peerId)
    val state by model.state.collectAsStateWithLifecycle()
    val chats = koinViewModel<ChatsViewModel>()
    val texts = rememberTexts()
    var dialog by rememberSaveable { mutableStateOf<PersonDialog?>(null) }
    val chatId = Conversation.personalId(PeerId(peerId))
    val online = state.reachability != Reachability.UNKNOWN
    val distance = texts.distance(state.reachability, state.hops, state.lastSeen)

    LaunchedEffect(state.openConversationId) {
        state.openConversationId?.let {
            model.onAction(PeerDetailsAction.ChatOpened)
            nav.open(Page.Chat, it)
        }
    }
    val warning = @Composable {
        StatusBanner("${state.name} has a new Ripple ID. Scan their code to be sure it is them.", bad = true) { model.onAction(PeerDetailsAction.DismissKeyWarning) }
    }
    val connection = when (state.reachability) {
        Reachability.DIRECT -> "Direct · nearby discovery active"
        Reachability.MULTI_HOP -> "Through other phones · $distance"
        Reachability.UNKNOWN -> "Not in range right now"
    }
    NearbyPersonScreen(
        Person(peerId, state.name), if (online) "Online · $distance" else distance, connection, nav.back,
        { model.onAction(PeerDetailsAction.StartChat) }, online, warning.takeIf { state.showKeyWarning },
    ) {
        Gap(26)
        Eyebrow("MANAGE")
        Gap(11)
        Column(verticalArrangement = rows) {
            if (!state.isContact) SymbolRow("＋", if (state.isRequest) "Accept request" else "Add to contacts", "Save this person on your phone") { model.onAction(PeerDetailsAction.AddContact) }
            if (state.verified) SymbolRow("✓", "Verified", "You scanned this person’s code")
            else SymbolRow("⌗", "Verify with QR code", "Be sure it is really ${state.name}") { nav.open(Page.Scan, peerId) }
            if (state.isContact) SymbolRow("♙", "Rename", "Only you see this name") { dialog = PersonDialog.RENAME }
            SymbolRow("⌕", "Search messages", "Find a message in this chat") { nav.open(Page.ChatSearch, chatId) }
            if (state.blocked) SymbolRow("◎", "Unblock", "Let this person write to you again") { model.onAction(PeerDetailsAction.SetBlocked(false)) }
            else SymbolRow("⊘", "Block", "Stop messages from this person") { dialog = PersonDialog.BLOCK }
            SymbolRow("×", "Delete chat", "Remove all messages from this phone") { dialog = PersonDialog.DELETE_CHAT }
            if (state.isContact) SymbolRow("×", "Delete contact", "Remove this person from your contacts") { dialog = PersonDialog.DELETE_CONTACT }
        }
    }
    val close = { dialog = null }
    when (dialog) {
        null -> {}
        PersonDialog.RENAME -> EditName("Rename ${state.name}", state.name, close) { model.onAction(PeerDetailsAction.Rename(it)) }
        PersonDialog.BLOCK -> Confirm("Block ${state.name}?", "You will not get messages from this person. You can unblock them later.", "Block", close) {
            model.onAction(PeerDetailsAction.SetBlocked(true))
        }
        PersonDialog.DELETE_CONTACT -> Confirm("Delete ${state.name}?", "This person is removed from your contacts.", "Delete contact", close) {
            model.onAction(PeerDetailsAction.DeleteContact)
        }
        PersonDialog.DELETE_CHAT -> Confirm("Delete this chat?", "All its messages are deleted from this phone. This cannot be undone.", "Delete chat", close) {
            chats.onAction(ChatsAction.DeleteConversation(chatId))
            nav.home("Chats")
        }
    }
}

@Composable
internal fun NewGroupPage(nav: Nav) {
    val model = koinViewModel<CreateGroupViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.createdConversationId) {
        state.createdConversationId?.let {
            model.onAction(CreateGroupAction.Opened)
            nav.home("Groups")
            nav.open(Page.Chat, it)
        }
    }
    CreateGroupScreen(
        state.name, { model.onAction(CreateGroupAction.NameChanged(it)) }, state.contacts.map { person(it, "") },
        state.selected.map { it.value }.toSet(), { model.onAction(CreateGroupAction.ToggleMember(PeerId(it))) },
        state.canCreate, nav.back,
    ) { model.onAction(CreateGroupAction.Create) }
}

@Composable
internal fun GroupInfoPage(groupId: String, nav: Nav) {
    val model = koinViewModel<GroupInfoViewModel>(groupId)
    val state by model.state.collectAsStateWithLifecycle()
    val groups = koinViewModel<GroupsViewModel>()
    val chatId = Conversation.groupId(groupId)
    var renaming by rememberSaveable { mutableStateOf(false) }
    var leaving by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }

    val admin = state.members.firstOrNull { it.isAdmin }?.name
    val count = if (state.members.size == 1) "1 member" else "${state.members.size} members"
    val refused = @Composable { StatusBanner("That change was not possible.", bad = true) { model.onAction(GroupInfoAction.DismissError) } }
    val me = state.members.firstOrNull { it.isMe }?.peerId?.value
    GroupInfoScreen(
        state.name, if (admin == null) count else "$count · Admin is $admin",
        state.members.map {
            Person(it.peerId.value, it.name, preview = (if (it.isMe) "You · " else "") + if (it.isAdmin) "Admin" else "Member")
        },
        nav.back, refused.takeIf { state.changeFailed },
        onMember = { member ->
            when {
                member.id == me -> null
                state.isAdmin -> ({ removing = member.id })
                else -> ({ nav.open(Page.Person, member.id) })
            }
        },
    ) {
        if (state.isAdmin && state.candidates.isNotEmpty()) {
            Gap(26)
            Eyebrow("ADD PEOPLE")
            Gap(13)
            Column(verticalArrangement = rows) {
                state.candidates.forEach { PersonRow(it.displayName, null, "Tap to add") { model.onAction(GroupInfoAction.AddMember(it.peerId)) } }
            }
        }
        Gap(26)
        Eyebrow("MANAGE")
        Gap(13)
        Column(verticalArrangement = rows) {
            if (state.isAdmin) SymbolRow("✳", "Rename group", "Everyone sees the new name") { renaming = true }
            SymbolRow("⌕", "Search messages", "Find a message in this chat") { nav.open(Page.ChatSearch, chatId) }
            if (state.isMember) SymbolRow("⊘", "Leave group", "You stop getting its messages") { leaving = true }
            SymbolRow("×", "Delete chat", "Remove all messages from this phone") { deleting = true }
        }
    }
    if (renaming) EditName("Group name", state.name, { renaming = false }) { model.onAction(GroupInfoAction.Rename(it)) }
    if (leaving) Confirm("Leave ${state.name}?", "Only the admin can add you again.", "Leave group", { leaving = false }) { model.onAction(GroupInfoAction.Leave) }
    if (deleting) Confirm("Delete this chat?", "All its messages are deleted from this phone. This cannot be undone.", "Delete chat", { deleting = false }) {
        groups.onAction(GroupsAction.DeleteConversation(chatId))
        nav.home("Groups")
    }
    state.members.firstOrNull { it.peerId.value == removing }?.let { member ->
        Confirm("Remove ${member.name}?", "This person stops getting messages from the group.", "Remove", { removing = null }) {
            model.onAction(GroupInfoAction.RemoveMember(member.peerId))
        }
    }
}

@Composable
internal fun MyQrPage(nav: Nav) {
    val state by koinViewModel<ProfileViewModel>().state.collectAsStateWithLifecycle()
    val code = remember(state.qrText) { qrRows(state.qrText) }
    MyQrScreen(state.displayName, state.peerId?.let { "Ripple ID ${it.shortId()}" }.orEmpty(), "Your personal code", code, nav.back) { nav.open(Page.Scan) }
}

/** [expected] is the PeerID to verify, or empty to add whoever is scanned. */
@Composable
internal fun ScanPage(expected: String, nav: Nav) {
    val model = koinViewModel<ScannerViewModel>(expected)
    val state by model.state.collectAsStateWithLifecycle()
    val again = { model.onAction(ScannerAction.ScanAgain) }
    val scanned = state.scannedPeerId
    when (val result = state.result) {
        null -> {
            val camera = rememberCamera()
            ScannerScreen(
                if (camera.allowed) "Hold still for a moment" else "The camera is not allowed yet",
                if (camera.allowed) "Show my QR code" else "Allow camera", nav.back,
                { if (camera.allowed) nav.open(Page.MyQr) else camera.ask() },
                if (expected.isEmpty()) "Scan a QR code" else "Verify ${state.expectedName}",
            ) { if (camera.allowed) CameraView { model.onAction(ScannerAction.CodeScanned(it)) } }
        }
        ScanResult.VERIFIED, ScanResult.CONTACT_ADDED -> if (scanned != null) {
            val person by koinViewModel<PeerDetailsViewModel>(scanned.value).state.collectAsStateWithLifecycle()
            ScanResultScreen(
                Person(scanned.value, person.name), if (result == ScanResult.VERIFIED) "Verified" else "Contact added",
                again, { nav.chatWith(scanned) }) { nav.open(Page.Contacts) }
        }
        else -> {
            val (title, text) = when (result) {
                ScanResult.MISMATCH -> "Codes do not match" to "This is not the code of ${state.expectedName}. Do not share anything private until you are sure who it is."
                ScanResult.OWN_CODE -> "This is your code" to "Scan the code on the other person’s phone."
                else -> "Not a Ripple code" to "Ask the other person to open My QR code in their Profile."
            }
            StateScreen("QR scanner", '⌗', true, title, text, "Scan again", again, "Back", nav.back)
        }
    }
}

@Composable
internal fun SettingsPage(dark: Boolean, onDark: (Boolean) -> Unit, nav: Nav) {
    val model = koinViewModel<SettingsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var batteryFree by remember { mutableStateOf(BatteryOptimization.isExempt(context)) }
    // The user may come back from the system's battery page.
    LifecycleResumeEffect(Unit) {
        batteryFree = BatteryOptimization.isExempt(context)
        onPauseOrDispose { }
    }
    SettingsScreen(dark, onDark, "Choose how Ripple looks and works.", nav.back) {
        Eyebrow("PRIVACY")
        Gap(10)
        Column(verticalArrangement = rows) {
            SwitchRow("✓", "Read receipts", "Others see when you read their messages", state.settings.readReceipts) { model.onAction(SettingsAction.SetReadReceipts(it)) }
            SwitchRow("✦", "Hide notification text", "Show only that a message arrived", state.settings.hideNotificationText) {
                model.onAction(SettingsAction.SetHideNotificationText(it))
            }
        }
        Gap(26)
        Eyebrow("THIS PHONE")
        Gap(10)
        Column(verticalArrangement = rows) {
            SymbolRow("⌁", "Run in the background", if (batteryFree) "Allowed · messages arrive any time" else "Limited by battery saving · tap to change") {
                context.startActivity(BatteryOptimization.settingsIntent())
            }
            SymbolRow("⊘", if (state.wiping) "Deleting…" else "Delete all data", "Erase your account and all chats") { model.onAction(SettingsAction.AskToWipe) }
        }
    }
    if (state.confirmingWipe) Confirm(
        "Delete everything?", "Your account, contacts and all chats are deleted from this phone. This cannot be undone.", "Delete everything",
        { model.onAction(SettingsAction.CancelWipe) },
    ) { model.onAction(SettingsAction.ConfirmWipe) }
}
