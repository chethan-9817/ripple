@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.ripple

import com.example.ripple.domain.NotificationPoster
import com.example.ripple.domain.Payload
import com.example.ripple.model.Conversation
import com.example.ripple.model.User
import com.example.ripple.ui.chat.ChatAction
import com.example.ripple.ui.chat.ChatViewModel
import com.example.ripple.ui.chats.ChatsViewModel
import com.example.ripple.ui.groupcreate.CreateGroupAction
import com.example.ripple.ui.groupcreate.CreateGroupViewModel
import com.example.ripple.ui.messageinfo.MessageInfoAction
import com.example.ripple.ui.messageinfo.MessageInfoViewModel
import com.example.ripple.ui.start.StartStep
import com.example.ripple.ui.start.StartViewModel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class ViewModelTest {
    private object SilentPoster : NotificationPoster {
        override fun show(conversationId: String, title: String, text: String?) = Unit
        override fun cancel(conversationId: String) = Unit
        override fun cancelAll() = Unit
    }

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private suspend fun TestScope.startApp(): TestApp {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return TestApp(this).also { it.start() }
    }

    /** View model state is only live while someone collects it. */
    private fun TestScope.keepCollecting(flow: Flow<*>) {
        backgroundScope.launch { flow.collect { } }
    }

    private fun TestApp.chatViewModel(id: String) = ChatViewModel(
        id, conversations, messages, contacts, groups, directory, chat, contactActions, visibility, SilentPoster,
    )

    @Test
    fun messageInfoDeletesOnlyThatMessage() = runTest {
        val app = startApp()
        val id = app.chatWith(ALICE)
        app.chat.send(id, "keep")
        app.chat.send(id, "delete")
        app.settle()
        val message = app.messagesIn(id).single { it.body == "delete" }
        val model = MessageInfoViewModel(message.senderId, message.id, app.messages, app.chat)
        model.onAction(MessageInfoAction.Delete)
        app.settle()
        assertEquals(listOf("keep"), app.messagesIn(id).map { it.body })
    }

    @Test
    fun chatSendsAndClearsTheDraft() = runTest {
        val app = startApp()
        val id = app.chatWith(ALICE)
        val model = app.chatViewModel(id)
        keepCollecting(model.state)
        app.settle()
        assertFalse(model.state.value.canSend)
        model.onAction(ChatAction.DraftChanged("hi"))
        app.settle()
        assertTrue(model.state.value.canSend)
        model.onAction(ChatAction.Send)
        app.settle()
        assertEquals("", model.state.value.draft)
        assertEquals("hi", model.state.value.messages.single().body)
    }

    @Test
    fun draftSurvivesLeavingTheChat() = runTest {
        val app = startApp()
        val id = app.chatWith(ALICE)
        val model = app.chatViewModel(id)
        keepCollecting(model.state)
        app.settle()
        model.onAction(ChatAction.DraftChanged("half a thou"))
        advanceTimeBy(1_000)
        app.settle()
        val reopened = app.chatViewModel(id)
        keepCollecting(reopened.state)
        app.settle()
        assertEquals("half a thou", reopened.state.value.draft)
    }

    @Test
    fun requestMustBeAcceptedBeforeReplying() = runTest {
        val app = startApp()
        app.receive(ALICE, Payload.Text("m1", null, 1, "hello"), "e1")
        val id = Conversation.personalId(ALICE)
        val chats = ChatsViewModel(app.conversations, app.contacts, app.chat)
        val model = app.chatViewModel(id)
        keepCollecting(model.state)
        keepCollecting(chats.state)
        model.onAction(ChatAction.DraftChanged("hi"))
        app.settle()
        assertTrue(model.state.value.isRequest)
        assertFalse(model.state.value.canSend)
        assertEquals(1, chats.state.value.requestCount)
        assertTrue(chats.state.value.conversations.isEmpty())

        model.onAction(ChatAction.AcceptRequest)
        app.settle()
        assertTrue(model.state.value.canSend)
        assertEquals(1, chats.state.value.conversations.size)
    }

    @Test
    fun openChatIsMarkedRead() = runTest {
        val app = startApp()
        val id = app.chatWith(ALICE)
        val model = app.chatViewModel(id)
        app.receive(ALICE, Payload.Text("m1", null, 1, "hello"), "e1")
        assertEquals(1, app.conversations.observe(id).first()?.unreadCount)
        model.onAction(ChatAction.ScreenShown)
        app.settle()
        assertEquals(0, app.conversations.observe(id).first()?.unreadCount)
        assertEquals(listOf<Payload>(Payload.Read(listOf("m1"))), app.sentTo(ALICE))
    }

    @Test
    fun creatingAGroupOpensItsChat() = runTest {
        val app = startApp()
        app.chatWith(ALICE)
        val model = CreateGroupViewModel(app.contacts, app.groupActions)
        keepCollecting(model.state)
        model.onAction(CreateGroupAction.NameChanged("Team"))
        model.onAction(CreateGroupAction.ToggleMember(ALICE))
        model.onAction(CreateGroupAction.Create)
        app.settle()
        val chat = assertNotNull(model.state.value.createdConversationId)
        assertEquals("Team", app.conversations.observe(chat).first()?.title)
    }

    @Test
    fun startFollowsOnboarding() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val app = TestApp(this)
        val model = StartViewModel(app.profile, app.settings, app.permissions)
        keepCollecting(model.state)
        app.settle()
        assertEquals(StartStep.SIGN_IN, model.state.value.step)
        app.profile.save(User(ME, "me", "", Long.MAX_VALUE))
        app.settle()
        assertEquals(StartStep.NAME, model.state.value.step)
        app.contactActions.setOwnName("Me")
        app.settle()
        assertEquals(StartStep.HOME, model.state.value.step)
    }
}
