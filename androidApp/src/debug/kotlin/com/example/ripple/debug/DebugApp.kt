package com.example.ripple.debug

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ripple.data.ThemeMode
import com.example.ripple.model.Conversation
import com.example.ripple.ui.app.koinViewModel
import com.example.ripple.ui.home.HomeAction
import com.example.ripple.ui.home.HomeViewModel
import com.example.ripple.ui.name.NameAction
import com.example.ripple.ui.name.NameViewModel
import com.example.ripple.ui.permissions.PermissionsAction
import com.example.ripple.ui.permissions.PermissionsViewModel
import com.example.ripple.ui.settings.SettingsViewModel
import com.example.ripple.ui.signin.SignInAction
import com.example.ripple.ui.signin.SignInViewModel
import com.example.ripple.ui.start.StartStep
import com.example.ripple.ui.start.StartViewModel

/** Every place the debug screen can show. */
internal sealed interface Place {
    data object Chats : Place
    data object Nearby : Place
    data object Groups : Place
    data object Ai : Place
    data object Profile : Place
    data object Requests : Place
    data object Contacts : Place
    data object Settings : Place
    data object NewGroup : Place
    data class Chat(val conversationId: String) : Place
    data class MessageInfo(val senderId: String, val messageId: String) : Place
    data class Person(val peerId: String) : Place
    data class Scan(val peerId: String) : Place
    data class GroupInfo(val groupId: String) : Place
}

@Composable
fun DebugApp() {
    val settings by koinViewModel<SettingsViewModel>().state.collectAsStateWithLifecycle()
    val start by koinViewModel<StartViewModel>().state.collectAsStateWithLifecycle()
    val dark = when (settings.settings.theme) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                when (start.step) {
                    StartStep.LOADING -> Text("Loading")
                    StartStep.SIGN_IN -> SignInPage()
                    StartStep.NAME -> NamePage()
                    StartStep.PERMISSIONS -> PermissionsPage()
                    StartStep.HOME -> HomePage()
                }
            }
        }
    }
}

@Composable
private fun SignInPage() {
    val model = koinViewModel<SignInViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val activity = LocalContext.current
    Page("Sign in (simulated)") {
        Action("Sign in with Google", enabled = !state.loading) { model.onAction(SignInAction.SignIn(activity)) }
        state.error?.let { Text("Error: $it") }
    }
}

@Composable
private fun NamePage() {
    val model = koinViewModel<NameViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    Page("Your name") {
        Field("Name", state.name) { model.onAction(NameAction.NameChanged(it)) }
        Action("Continue", enabled = state.canContinue) { model.onAction(NameAction.Save) }
    }
}

@Composable
private fun PermissionsPage() {
    val model = koinViewModel<PermissionsViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        model.onAction(PermissionsAction.Refresh)
    }
    Page("Permissions") {
        state.items.forEach { item ->
            Line(item.permission.name, if (item.granted) "Granted" else "Tap to allow") {
                if (!item.granted) launcher.launch(item.androidPermissions.toTypedArray())
            }
        }
        Action("Continue") { model.onAction(PermissionsAction.Continue) }
    }
}

@Composable
private fun HomePage() {
    val model = koinViewModel<HomeViewModel>()
    val state by model.state.collectAsStateWithLifecycle()
    val places = remember { mutableStateListOf<Place>(Place.Chats) }
    val open: (Place) -> Unit = { places.add(it) }
    val back: () -> Unit = { if (places.size > 1) places.removeAt(places.lastIndex) }
    val show: (Place) -> Unit = {
        places.clear()
        places.add(it)
    }

    BackHandler(enabled = places.size > 1, onBack = back)
    LaunchedEffect(state.openConversationId) {
        state.openConversationId?.let { id ->
            show(if (id == Conversation.AI_ID) Place.Ai else Place.Chat(id))
            model.onAction(HomeAction.ChatOpened)
        }
    }

    Column {
        Text("${state.header}  Banner: ${state.banner}  Certificate: ${state.certificate}")
        Row {
            Action("Chats ${state.unreadChats}") { show(Place.Chats) }
            Action("Nearby") { show(Place.Nearby) }
            Action("Groups ${state.unreadGroups}") { show(Place.Groups) }
            Action("AI ${state.unreadAi}") { show(Place.Ai) }
            Action("Me") { show(Place.Profile) }
        }
        when (val place = places.last()) {
            Place.Chats -> ChatsPage(open)
            Place.Nearby -> NearbyPage(open)
            Place.Groups -> GroupsPage(open)
            Place.Ai -> AiPage()
            Place.Profile -> ProfilePage(open)
            Place.Requests -> RequestsPage(open)
            Place.Contacts -> ContactsPage(open)
            Place.Settings -> SettingsPage()
            Place.NewGroup -> NewGroupPage { show(Place.Chat(it)) }
            is Place.Chat -> ChatPage(place.conversationId, open)
            is Place.MessageInfo -> MessageInfoPage(place.senderId, place.messageId)
            is Place.Person -> PersonPage(place.peerId, open)
            is Place.Scan -> ScanPage(place.peerId)
            is Place.GroupInfo -> GroupInfoPage(place.groupId)
        }
    }
}
