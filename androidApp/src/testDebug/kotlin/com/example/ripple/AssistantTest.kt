package com.example.ripple

import com.example.ripple.domain.AssistantActions
import com.example.ripple.fake.FakeCrypto
import com.example.ripple.model.Conversation
import com.example.ripple.model.MessageStatus
import com.example.ripple.service.DeliveryDecision.Accepted
import com.example.ripple.service.DeliveryDecision.AlreadyAccepted
import com.example.ripple.service.PacketAad
import com.example.ripple.service.SendState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AssistantTest {
    private fun TestApp.assistant() = AssistantActions(config, conversations, chat)

    private fun TestApp.sentToAi(): List<String> = sentMessages(AI_PC).map {
        FakeCrypto.open(PacketAad.of(ME, AI_PC), it.payload).decodeToString()
    }

    private suspend fun TestApp.startWithAi() {
        start()
        identity.openSession(AI_PC)
    }

    @Test
    fun questionsAreSentAsPlainText() = runTest {
        val app = TestApp(this).also { it.startWithAi() }
        val ai = app.assistant()
        ai.ask("why?", webSearch = false)
        ai.ask("news?", webSearch = true)
        ai.clearContext()
        ai.askStatus()
        app.settle()
        assertEquals(listOf("why?", "/web news?", "/reset", "/status"), app.sentToAi())
    }

    @Test
    fun aiPcNeverGetsOurOtherPayloads() = runTest {
        val app = TestApp(this).also { it.start() }
        app.assistant().ask("why?", webSearch = false)
        app.settle()
        app.answerHandshake(AI_PC)
        app.receiveText(AI_PC, "> why?\nBecause.", "reply")
        app.chat.markRead(Conversation.AI_ID)
        app.settle()
        assertEquals(listOf("why?"), app.sentToAi())
    }

    @Test
    fun replyUsesTheEnvelopeIdAndLocalOrder() = runTest {
        val app = TestApp(this).also { it.startWithAi() }
        app.assistant().ask("why?", webSearch = false)
        app.settle()
        assertTrue(AssistantActions.isWaiting(app.messagesIn(Conversation.AI_ID)))
        assertEquals(Accepted, app.receiveText(AI_PC, "> why?\nBecause.", "reply"))
        assertEquals(AlreadyAccepted, app.receiveText(AI_PC, "> why?\nBecause.", "reply"))
        val messages = app.messagesIn(Conversation.AI_ID)
        assertEquals(listOf(1L, 2L), messages.map { it.sortKey })
        assertEquals("reply", messages.last().id)
        assertFalse(AssistantActions.isWaiting(messages))
    }

    @Test
    fun unconfirmedQuestionIsOnlyRetriedByHand() = runTest {
        val app = TestApp(this).also { it.startWithAi() }
        app.assistant().ask("why?", webSearch = false)
        app.settle()
        app.report(app.sentMessages(AI_PC).single().messageId, SendState.UNCONFIRMED)
        app.mesh.showPeer(AI_PC)
        app.settle()
        assertEquals(1, app.sentToAi().size)
        assertEquals(MessageStatus.UNCONFIRMED, app.statusOf(Conversation.AI_ID))

        app.chat.retry(app.onlyMessage(Conversation.AI_ID).id)
        app.settle()
        app.answerHandshake(AI_PC)
        assertEquals(2, app.sentToAi().size)
    }

    @Test
    fun expiredQuestionIsResentByItself() = runTest {
        val app = TestApp(this).also { it.startWithAi() }
        app.assistant().ask("why?", webSearch = false)
        app.settle()
        app.report(app.sentMessages(AI_PC).single().messageId, SendState.EXPIRED)
        app.mesh.showPeer(AI_PC)
        app.settle()
        assertEquals(2, app.sentToAi().size)
    }

    @Test
    fun nothingIsSentWithoutAPeerId() = runTest {
        val app = TestApp(this).also { it.start() }
        val ai = AssistantActions(AppConfig(), app.conversations, app.chat)
        assertFalse(ai.isConfigured)
        assertFalse(ai.ask("why?", webSearch = false))
    }
}
