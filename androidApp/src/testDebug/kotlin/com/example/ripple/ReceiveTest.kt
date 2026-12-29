@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.ripple

import com.example.ripple.domain.Payload
import com.example.ripple.fake.FakeCrypto
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.RequestState
import com.example.ripple.service.DeliveryDecision.Accepted
import com.example.ripple.service.DeliveryDecision.AlreadyAccepted
import com.example.ripple.service.DeliveryDecision.Rejected
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.SendState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

class ReceiveTest {
    private val aliceChat = "p:${ALICE.value}"

    private fun text(id: String, body: String = id, sortKey: Long = 1) = Payload.Text(id, null, sortKey, body)

    @Test
    fun strangerBecomesARequest() = runTest {
        val app = TestApp(this).also { it.start() }
        assertEquals(Accepted, app.receive(ALICE, text("m1", "hello"), "e1"))
        assertEquals("hello", app.onlyMessage(aliceChat).body)
        assertEquals(RequestState.PENDING, app.contacts.get(ALICE)?.requestState)
        assertEquals(1, app.conversations.observe(aliceChat).first()?.unreadCount)
        assertEquals("hello", app.notified.single().body)
    }

    @Test
    fun sameEnvelopeIsAcceptedOnce() = runTest {
        val app = TestApp(this).also { it.start() }
        app.receive(ALICE, text("m1"), "e1")
        assertEquals(AlreadyAccepted, app.receive(ALICE, text("m1"), "e1"))
        app.receive(ALICE, Payload.Profile("Alice"), "e2")
        assertEquals(AlreadyAccepted, app.receive(ALICE, Payload.Profile("Alice"), "e2"))
        assertEquals(1, app.messagesIn(aliceChat).size)
    }

    @Test
    fun envelopeIdsAreSeparatePerSender() = runTest {
        val app = TestApp(this).also { it.start() }
        assertEquals(Accepted, app.receive(ALICE, text("m1"), "e1"))
        assertEquals(Accepted, app.receive(BOB, text("m1"), "e1"))
    }

    @Test
    fun resentMessageIsNotShownTwiceEvenAfterDelete() = runTest {
        val app = TestApp(this).also { it.start() }
        app.receive(ALICE, text("m1"), "e1")
        assertEquals(Accepted, app.receive(ALICE, text("m1"), "e2"))
        assertEquals(1, app.messagesIn(aliceChat).size)
        app.chat.deleteMessage(ALICE, "m1")
        assertEquals(Accepted, app.receive(ALICE, text("m1"), "e3"))
        assertTrue(app.messagesIn(aliceChat).isEmpty())
        assertEquals(1, app.notified.size)
    }

    @Test
    fun blockedSenderIsRejected() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.setBlocked(ALICE, true)
        assertEquals(Rejected, app.receive(ALICE, text("m1"), "e1"))
        assertTrue(app.messagesIn(aliceChat).isEmpty())
    }

    @Test
    fun badPacketStartsOneHandshakeAndKeepsTheSession() = runTest {
        val app = TestApp(this).also { it.start() }
        app.chatWith(ALICE)
        val junk = byteArrayOf(1, 2, 3)
        assertEquals(Rejected, app.receiveRaw(ALICE, junk, "e1", EnvelopeKind.MESSAGE))
        advanceTimeBy(20_000)
        assertEquals(Rejected, app.receiveRaw(ALICE, junk, "e2", EnvelopeKind.MESSAGE))
        assertEquals(1, app.sentHandshakes(ALICE).size)
        assertTrue(app.identity.hasSession(ALICE))
        assertTrue(app.identity.cleared.isEmpty())

        advanceTimeBy(60_000)
        app.receiveRaw(ALICE, junk, "e3", EnvelopeKind.MESSAGE)
        assertEquals(2, app.sentHandshakes(ALICE).size)
    }

    @Test
    fun readFromSomeoneElseIsIgnored() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        app.report(app.sentMessages(ALICE).single().messageId, SendState.DELIVERED)
        val id = app.onlyMessage(chat).id
        app.receive(BOB, Payload.Read(listOf(id)), "r1")
        assertEquals(MessageStatus.DELIVERED, app.statusOf(chat))
    }

    @Test
    fun replySortsAfterWhatItAnswers() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.receive(ALICE, text("late", sortKey = 8), "e1")
        app.receive(ALICE, text("early", sortKey = 3), "e2")
        app.chat.send(chat, "mine")
        assertEquals(listOf("early", "late", "mine"), app.messagesIn(chat).map { it.body })
        assertEquals(9, app.messagesIn(chat).last().sortKey)
    }

    @Test
    fun readingSendsReceiptsOnlyWhenAllowed() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.receive(ALICE, text("m1"), "e1")
        app.settings.setReadReceipts(false)
        app.chat.markRead(chat)
        app.settle()
        assertTrue(app.sentTo(ALICE).isEmpty())

        app.receive(ALICE, text("m2"), "e2")
        app.settings.setReadReceipts(true)
        app.chat.markRead(chat)
        app.settle()
        assertEquals(listOf<Payload>(Payload.Read(listOf("m2"))), app.sentTo(ALICE))
        assertEquals(0, app.conversations.observe(chat).first()?.unreadCount)
    }

    @Test
    fun peerHandshakeIsAnswered() = runTest {
        val app = TestApp(this).also { it.start() }
        val hello = FakeCrypto.hello("alice")
        assertEquals(Accepted, app.receiveRaw(ALICE, hello, "h1", EnvelopeKind.HANDSHAKE))
        assertEquals(1, app.sentHandshakes(ALICE).size)
        assertEquals("alice", app.contacts.get(ALICE)?.userId)
        assertEquals(listOf<Payload>(Payload.Profile("Me")), app.sentTo(ALICE))
    }
}
