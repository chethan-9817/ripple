package com.example.ripple.ui.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ripple.data.ConversationRepository
import com.example.ripple.model.PeerId
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext
import org.koin.core.parameter.parametersOf

/** Every page after sign-in. The comment says which value follows the page's name in the back stack. */
internal enum class Page {
    /** A tab's name. */
    Home,
    Search,
    Requests,
    /** A conversation ID. */
    Chat,
    /** A conversation ID. */
    ChatSearch,
    /** senderId/messageId. */
    MessageInfo,
    /** Empty, or a question to put in the message box. */
    AiChat,
    /** A PeerID. */
    Person,
    Contacts,
    /** A PeerID to verify, or empty to add whoever is scanned. */
    Scan,
    MyQr,
    NewGroup,
    /** A group ID. */
    GroupInfo,
    Settings,
}

/** What a page can do to move around. */
internal class Nav(
    val open: (Page, String) -> Unit,
    val back: () -> Unit,
    /** Shows a tab and closes everything else. */
    val home: (tab: String) -> Unit,
    /** Opens the chat with a person, and creates it first when needed. */
    val chatWith: (PeerId) -> Unit,
) {
    fun open(page: Page) = open(page, "")
}

/** Gives each open page its own view models, so a closed page never leaves old text or results behind. */
internal class PageStores : ViewModel() {
    private class Owner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }

    private val owners = HashMap<String, Owner>()

    @Composable
    fun Provide(page: String, content: @Composable () -> Unit) {
        val owner = remember(page) { owners.getOrPut(page) { Owner() } }
        CompositionLocalProvider(LocalViewModelStoreOwner provides owner, content = content)
    }

    /** Ends the view models of all other pages and returns those pages. */
    fun keepOnly(pages: Collection<String>): List<String> {
        val closed = owners.keys.filter { it !in pages }
        closed.forEach { owners.remove(it)?.viewModelStore?.clear() }
        return closed
    }

    override fun onCleared() {
        keepOnly(emptyList())
    }
}

/** Gets a view model from Koin. [args] are the IDs it needs. */
@Composable
internal inline fun <reified T : ViewModel> koinViewModel(vararg args: String): T {
    val key = T::class.java.name + args.joinToString(prefix = ":")
    return viewModel(key = key) { GlobalContext.get().get<T> { parametersOf(*args) } }
}

/** Runs [shown] while the page is on screen and resumed, and [hidden] afterwards. */
@Composable
internal fun WhileOnScreen(key: String, shown: () -> Unit, hidden: () -> Unit) {
    LifecycleResumeEffect(key) {
        shown()
        onPauseOrDispose { hidden() }
    }
}

@Composable
internal fun rememberChatWith(open: (conversationId: String) -> Unit): (PeerId) -> Unit {
    val scope = rememberCoroutineScope()
    val conversations = remember { GlobalContext.get().get<ConversationRepository>() }
    return { peer -> scope.launch { open(conversations.openPersonal(peer)) } }
}
