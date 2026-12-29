package com.example.ripple.ui.app

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ripple.model.Conversation
import com.example.ripple.model.RadioBanner
import com.example.ripple.ui.components.RippleScreen
import com.example.ripple.ui.components.Tab
import com.example.ripple.ui.home.HomeAction
import com.example.ripple.ui.home.HomeUiState
import com.example.ripple.ui.home.HomeViewModel
import com.example.ripple.ui.screens.HomeFrame
import com.example.ripple.ui.start.StartStep
import com.example.ripple.ui.start.StartViewModel
import kotlinx.coroutines.delay

private fun tabPage(tab: Tab) = "${Page.Home}/$tab"

/** Long enough for a closed page to finish saving. */
private const val CLOSE_DELAY_MILLIS = 2_000L

/** Signs the user in, then shows the pages. [dark] is the mode in use, and [onDark] changes it. */
@Composable
fun AppRoot(dark: Boolean, onDark: (Boolean) -> Unit) {
    val start by koinViewModel<StartViewModel>().state.collectAsStateWithLifecycle()
    val step = start.step
    // A page is its name and one value, such as "Person/0a1b".
    var stack by rememberSaveable { mutableStateOf(listOf(tabPage(Tab.Chats))) }
    val pages = if (step == StartStep.HOME) stack else listOf(step.name)
    val stores = viewModel { PageStores() }
    val saved = rememberSaveableStateHolder()

    LaunchedEffect(pages) {
        // Signed out, for example after deleting all data: begin at the first page next time.
        if (step == StartStep.SIGN_IN) stack = listOf(tabPage(Tab.Chats))
        // While loading, the pages to return to are not known yet.
        if (step == StartStep.LOADING) return@LaunchedEffect
        delay(CLOSE_DELAY_MILLIS)
        stores.keepOnly(pages).forEach(saved::removeState)
    }

    val open: (Page, String) -> Unit = { page, value ->
        val next = "$page/$value"
        // Going to a page that is already open returns to it, so Back never walks in circles.
        stack = if (next in stack) stack.take(stack.indexOf(next) + 1) else stack + next
    }
    val nav = Nav(
        open = open,
        back = { if (stack.size > 1) stack = stack.dropLast(1) },
        home = { stack = listOf("${Page.Home}/$it") },
        chatWith = rememberChatWith { open(Page.Chat, it) },
    )

    val model = koinViewModel<HomeViewModel>()
    val home by model.state.collectAsStateWithLifecycle()
    LaunchedEffect(home.openConversationId, step) {
        if (step == StartStep.HOME) home.openConversationId?.let { id ->
            stack = when {
                id == Conversation.AI_ID -> listOf(tabPage(Tab.Ai), "${Page.AiChat}/")
                id.startsWith("g:") -> listOf(tabPage(Tab.Groups), "${Page.Chat}/$id")
                else -> listOf(tabPage(Tab.Chats), "${Page.Chat}/$id")
            }
            model.onAction(HomeAction.ChatOpened)
        }
    }
    BackHandler(step == StartStep.HOME && stack != listOf(tabPage(Tab.Chats))) {
        if (stack.size > 1) nav.back() else nav.home(Tab.Chats.name)
    }
    val page = pages.last()
    saved.SaveableStateProvider(page) {
        stores.Provide(page) {
            when (step) {
                StartStep.LOADING -> RippleScreen({}) {}
                StartStep.SIGN_IN -> SignInPage()
                StartStep.NAME -> NamePage()
                StartStep.PERMISSIONS -> PermissionsPage()
                StartStep.HOME -> ShowPage(page, nav, home, dark, onDark)
            }
        }
    }
}

@Composable
private fun ShowPage(page: String, nav: Nav, home: HomeUiState, dark: Boolean, onDark: (Boolean) -> Unit) {
    val value = page.substringAfter('/')
    when (Page.valueOf(page.substringBefore('/'))) {
        Page.Home -> {
            val unread = buildSet {
                if (home.unreadChats + home.requestCount > 0) add(Tab.Chats)
                if (home.unreadGroups > 0) add(Tab.Groups)
                if (home.unreadAi > 0) add(Tab.Ai)
            }
            val bad = home.banner != RadioBanner.NONE
            val frame = HomeFrame({ nav.home(it.name) }, home.headerText, bad, unread)
            when (Tab.valueOf(value)) {
                Tab.Ai -> AiTab(frame, nav)
                Tab.Groups -> GroupsTab(frame, nav)
                Tab.Chats -> ChatsTab(frame, home, nav)
                Tab.Nearby -> NearbyTab(frame, nav)
                Tab.Profile -> ProfileTab(frame, nav)
            }
        }
        Page.Search -> SearchPage(nav)
        Page.Requests -> RequestsPage(nav)
        Page.Chat -> ChatPage(value, nav)
        Page.ChatSearch -> ChatSearchPage(value, nav)
        Page.MessageInfo -> MessageInfoPage(value.substringBefore('/'), value.substringAfter('/'), nav)
        Page.AiChat -> AiChatPage(value, nav)
        Page.Person -> PersonPage(value, nav)
        Page.Contacts -> ContactsPage(nav)
        Page.Scan -> ScanPage(value, nav)
        Page.MyQr -> MyQrPage(nav)
        Page.NewGroup -> NewGroupPage(nav)
        Page.GroupInfo -> GroupInfoPage(value, nav)
        Page.Settings -> SettingsPage(dark, onDark, nav)
    }
}
