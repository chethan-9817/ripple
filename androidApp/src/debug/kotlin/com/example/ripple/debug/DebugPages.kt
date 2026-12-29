package com.example.ripple.debug

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.data.ThemeMode
import com.example.ripple.model.Conversation
import com.example.ripple.model.Message
import com.example.ripple.notification.BatteryOptimization
import com.example.ripple.ui.app.WhileOnScreen
import com.example.ripple.ui.app.koinViewModel
import com.example.ripple.ui.assistant.AssistantAction
import com.example.ripple.ui.assistant.AssistantViewModel
import com.example.ripple.ui.chat.ChatAction
import com.example.ripple.ui.chat.ChatViewModel
import com.example.ripple.ui.chats.ChatsAction
import com.example.ripple.ui.chats.ChatsViewModel
import com.example.ripple.ui.contacts.ContactsAction
import com.example.ripple.ui.contacts.ContactsViewModel
import com.example.ripple.ui.groupcreate.CreateGroupAction
import com.example.ripple.ui.groupcreate.CreateGroupViewModel
import com.example.ripple.ui.groupinfo.GroupInfoAction
import com.example.ripple.ui.groupinfo.GroupInfoViewModel
import com.example.ripple.ui.groups.GroupsAction
import com.example.ripple.ui.groups.GroupsViewModel
import com.example.ripple.ui.messageinfo.MessageInfoAction
import com.example.ripple.ui.messageinfo.MessageInfoViewModel
import com.example.ripple.ui.nearby.NearbyAction
import com.example.ripple.ui.nearby.NearbyViewModel
import com.example.ripple.ui.peer.PeerDetailsAction
import com.example.ripple.ui.peer.PeerDetailsViewModel
import com.example.ripple.ui.profile.ProfileAction
import com.example.ripple.ui.profile.ProfileViewModel
import com.example.ripple.ui.requests.RequestsAction
import com.example.ripple.ui.requests.RequestsViewModel
import com.example.ripple.ui.scanner.ScannerAction
import com.example.ripple.ui.scanner.ScannerViewModel
import com.example.ripple.ui.settings.SettingsAction
import com.example.ripple.ui.settings.SettingsViewModel

@Composable
internal fun ChatsPage(open: (Place) -> Unit) {
    val model = koinViewModel<ChatsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page("Chats") {
        Line("Message requests: ${state.requestCount}") { open(Place.Requests) }
        Field("Search chats", state.query) { model.onAction(ChatsAction.QueryChanged(it)) }
        state.conversations.forEach { ConversationLine(it, open) { id -> model.onAction(ChatsAction.DeleteConversation(id)) } }
    }
}

@Composable
private fun ConversationLine(chat: Conversation, open: (Place) -> Unit, delete: (String) -> Unit) {
    val preview = if (chat.draft.isNotBlank()) "Draft: ${chat.draft}" else chat.lastMessage.orEmpty()
    Line("${chat.title} (${chat.unreadCount})", preview) { open(Place.Chat(chat.id)) }
    Action("Delete chat") { delete(chat.id) }
}

@Composable
internal fun ChatPage(conversationId: String, open: (Place) -> Unit) {
    val model = koinViewModel<ChatViewModel>(conversationId)
    val state by model.state.collectAsStateWithLifecycle()
    WhileOnScreen(
        conversationId,
        shown = { model.onAction(ChatAction.ScreenShown) },
        hidden = { model.onAction(ChatAction.ScreenHidden) },
    )
    Page(state.title) {
        state.peerId?.let { peer ->
            Line(describe(state.reachability, state.hops, state.lastSeen), "Tap for details") {
                open(Place.Person(peer.value))
            }
        }
        state.groupId?.let { id -> Line("Group info") { open(Place.GroupInfo(id)) } }
        if (state.showKeyWarning) {
            Text("Warning: this person has a new Ripple ID.")
            Action("Dismiss") { model.onAction(ChatAction.DismissKeyWarning) }
        }
        Field("Search messages", state.searchQuery) { model.onAction(ChatAction.SearchChanged(it)) }
        state.searchResults.forEach { Text("Found: ${it.body}") }
        if (state.hasOlderMessages) Action("Older messages") { model.onAction(ChatAction.LoadOlder) }
        state.messages.forEach { message ->
            MessageLine(
                message,
                info = { open(Place.MessageInfo(message.senderId.value, message.id)) },
                retry = { model.onAction(ChatAction.Retry(message.id)) },
                delete = { model.onAction(ChatAction.DeleteMessage(message.senderId, message.id)) },
            )
        }
        if (state.isRequest) {
            Row {
                Action("Accept") { model.onAction(ChatAction.AcceptRequest) }
                Action("Block") { model.onAction(ChatAction.Block) }
            }
        }
        if (state.blocked) Text("Blocked")
        if (!state.isMember) Text("You are not in this group")
        Field("Message", state.draft) { model.onAction(ChatAction.DraftChanged(it)) }
        if (state.draftTooLong) Text("Too long")
        Action("Send", enabled = state.canSend) { model.onAction(ChatAction.Send) }
    }
}

@Composable
private fun MessageLine(message: Message, info: () -> Unit, retry: () -> Unit, delete: () -> Unit) {
    val from = if (message.outgoing) "Me, ${message.status}" else message.senderName
    Line(message.body, from, onClick = info)
    Row {
        if (message.outgoing && message.status.canRetry) Action("Retry", onClick = retry)
        Action("Delete", onClick = delete)
    }
}

@Composable
internal fun MessageInfoPage(senderId: String, messageId: String) {
    val model = koinViewModel<MessageInfoViewModel>(senderId, messageId)
    val state by model.state.collectAsStateWithLifecycle()
    Page("Message info") {
        Text(state.message?.body ?: "Deleted")
        state.deliveries.forEach {
            Line("${it.name}: ${it.status}", "Sent ${it.sentAt}, delivered ${it.deliveredAt}, read ${it.readAt}")
        }
        if (state.message?.status?.canRetry == true) Action("Retry") { model.onAction(MessageInfoAction.Retry) }
    }
}

@Composable
internal fun RequestsPage(open: (Place) -> Unit) {
    val model = koinViewModel<RequestsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page("Message requests") {
        state.requests.forEach { person ->
            Line(person.displayName) { open(Place.Chat(Conversation.personalId(person.peerId))) }
            Row {
                Action("Accept") { model.onAction(RequestsAction.Accept(person.peerId)) }
                Action("Block") { model.onAction(RequestsAction.Block(person.peerId)) }
            }
        }
    }
}

@Composable
internal fun NearbyPage(open: (Place) -> Unit) {
    val model = koinViewModel<NearbyViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { model.onAction(NearbyAction.Refresh) }
    Page("Nearby") {
        Action("Refresh", enabled = !state.refreshing) { model.onAction(NearbyAction.Refresh) }
        state.peers.forEach { peer ->
            Line(peer.name, describe(peer.reachability, peer.hops, peer.lastSeen)) { open(Place.Person(peer.peerId.value)) }
        }
    }
}

@Composable
internal fun PersonPage(peerId: String, open: (Place) -> Unit) {
    val model = koinViewModel<PeerDetailsViewModel>(peerId)
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.openConversationId) {
        state.openConversationId?.let {
            open(Place.Chat(it))
            model.onAction(PeerDetailsAction.ChatOpened)
        }
    }
    Page(state.name) {
        Text(describe(state.reachability, state.hops, state.lastSeen))
        Text("ripple:$peerId")
        Text("Contact: ${state.isContact}  Verified: ${state.verified}  Blocked: ${state.blocked}")
        if (state.showKeyWarning) {
            Action("Dismiss new ID warning") { model.onAction(PeerDetailsAction.DismissKeyWarning) }
        }
        Action("Chat") { model.onAction(PeerDetailsAction.StartChat) }
        if (!state.isContact) Action("Add contact") { model.onAction(PeerDetailsAction.AddContact) }
        Action("Verify code") { open(Place.Scan(peerId)) }
        Action(if (state.blocked) "Unblock" else "Block") {
            model.onAction(PeerDetailsAction.SetBlocked(!state.blocked))
        }
        if (state.isContact) {
            Submit("New name", "Rename") { model.onAction(PeerDetailsAction.Rename(it)) }
            Action("Delete contact") { model.onAction(PeerDetailsAction.DeleteContact) }
        }
    }
}

@Composable
internal fun ScanPage(peerId: String) {
    val model = koinViewModel<ScannerViewModel>(peerId)
    val state by model.state.collectAsStateWithLifecycle()
    Page(if (peerId.isEmpty()) "Add by code" else "Verify ${state.expectedName}") {
        Submit("Type the QR text", "Check") { model.onAction(ScannerAction.CodeScanned(it)) }
        state.result?.let {
            Text("Result: $it")
            Action("Scan again") { model.onAction(ScannerAction.ScanAgain) }
        }
    }
}

@Composable
internal fun ContactsPage(open: (Place) -> Unit) {
    val model = koinViewModel<ContactsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page("Contacts") {
        Action("Add by code") { open(Place.Scan("")) }
        state.contacts.forEach { person ->
            Line(person.displayName, if (person.blocked) "Blocked" else "") { open(Place.Person(person.peerId.value)) }
            Row {
                Action(if (person.blocked) "Unblock" else "Block") {
                    model.onAction(ContactsAction.SetBlocked(person.peerId, !person.blocked))
                }
                Action("Delete") { model.onAction(ContactsAction.Delete(person.peerId)) }
            }
        }
    }
}

@Composable
internal fun GroupsPage(open: (Place) -> Unit) {
    val model = koinViewModel<GroupsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page("Groups") {
        Action("New group") { open(Place.NewGroup) }
        state.groups.forEach { ConversationLine(it, open) { id -> model.onAction(GroupsAction.DeleteConversation(id)) } }
    }
}

@Composable
internal fun NewGroupPage(created: (String) -> Unit) {
    val model = koinViewModel<CreateGroupViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.createdConversationId) {
        state.createdConversationId?.let {
            model.onAction(CreateGroupAction.Opened)
            created(it)
        }
    }
    Page("New group") {
        Field("Group name", state.name) { model.onAction(CreateGroupAction.NameChanged(it)) }
        if (state.contacts.isEmpty()) Text("Add a contact first")
        state.contacts.forEach { person ->
            Toggle(person.displayName, person.peerId in state.selected) {
                model.onAction(CreateGroupAction.ToggleMember(person.peerId))
            }
        }
        Action("Create", enabled = state.canCreate) { model.onAction(CreateGroupAction.Create) }
    }
}

@Composable
internal fun GroupInfoPage(groupId: String) {
    val model = koinViewModel<GroupInfoViewModel>(groupId)
    val state by model.state.collectAsStateWithLifecycle()
    Page(state.name) {
        if (state.changeFailed) {
            Text("That change was refused")
            Action("OK") { model.onAction(GroupInfoAction.DismissError) }
        }
        state.members.forEach { member ->
            Line(member.name, listOfNotNull("Admin".takeIf { member.isAdmin }, "You".takeIf { member.isMe }).joinToString())
            if (state.isAdmin && !member.isMe) {
                Action("Remove") { model.onAction(GroupInfoAction.RemoveMember(member.peerId)) }
            }
        }
        if (state.isAdmin) {
            state.candidates.forEach { person ->
                Action("Add ${person.displayName}") { model.onAction(GroupInfoAction.AddMember(person.peerId)) }
            }
            Submit("New group name", "Rename", state.name) { model.onAction(GroupInfoAction.Rename(it)) }
        }
        if (state.isMember) Action("Leave group") { model.onAction(GroupInfoAction.Leave) }
    }
}

@Composable
internal fun AiPage() {
    val model = koinViewModel<AssistantViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    WhileOnScreen(
        "ai",
        shown = { model.onAction(AssistantAction.ScreenShown) },
        hidden = { model.onAction(AssistantAction.ScreenHidden) },
    )
    Page("AI") {
        Text(if (state.reachable) "Reachable" else "Not in range")
        if (state.hasOlderMessages) Action("Older messages") { model.onAction(AssistantAction.LoadOlder) }
        state.messages.forEach { message ->
            MessageLine(
                message,
                info = {},
                retry = { model.onAction(AssistantAction.Retry(message.id)) },
                delete = { model.onAction(AssistantAction.DeleteMessage(message)) },
            )
        }
        if (state.waiting) Text("Waiting for an answer")
        Toggle("Web search", state.webSearch) { model.onAction(AssistantAction.SetWebSearch(it)) }
        Field("Question", state.draft) { model.onAction(AssistantAction.DraftChanged(it)) }
        Action("Send", enabled = state.canSend) { model.onAction(AssistantAction.Send) }
        Row {
            Action("Clear context") { model.onAction(AssistantAction.ClearContext) }
            Action("Status") { model.onAction(AssistantAction.AskStatus) }
        }
    }
}

@Composable
internal fun ProfilePage(open: (Place) -> Unit) {
    val model = koinViewModel<ProfileViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page(state.displayName) {
        Text("My code: ${state.qrText}")
        Submit("Name", "Save name", state.displayName) { model.onAction(ProfileAction.SaveName(it)) }
        Action("Contacts") { open(Place.Contacts) }
        Action("Settings") { open(Place.Settings) }
    }
}

@Composable
internal fun SettingsPage() {
    val model = koinViewModel<SettingsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Page("Settings") {
        Row {
            ThemeMode.entries.forEach { mode ->
                Action(mode.name, enabled = mode != state.settings.theme) { model.onAction(SettingsAction.SetTheme(mode)) }
            }
        }
        Toggle("Read receipts", state.settings.readReceipts) { model.onAction(SettingsAction.SetReadReceipts(it)) }
        Toggle("Hide notification text", state.settings.hideNotificationText) {
            model.onAction(SettingsAction.SetHideNotificationText(it))
        }
        Text("Battery exempt: ${BatteryOptimization.isExempt(context)}")
        Action("Battery settings") { context.startActivity(BatteryOptimization.settingsIntent()) }
        if (state.confirmingWipe) {
            Text("Delete everything on this phone?")
            Action("Delete everything") { model.onAction(SettingsAction.ConfirmWipe) }
            Action("Cancel") { model.onAction(SettingsAction.CancelWipe) }
        } else {
            Action("Wipe all data", enabled = !state.wiping) { model.onAction(SettingsAction.AskToWipe) }
        }
    }
}
