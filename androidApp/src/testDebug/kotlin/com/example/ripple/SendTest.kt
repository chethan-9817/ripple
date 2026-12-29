@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.ripple

import com.example.ripple.domain.Payload
import com.example.ripple.model.MessageStatus
import com.example.ripple.service.IdentityException
import com.example.ripple.service.SendResult
import com.example.ripple.service.SendState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest

class SendTest {
    @Test
    fun statusFollowsMeshAndReadReceipt() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        assertTrue(app.chat.send(chat, "hi"))
        app.settle()
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
        val envelope = app.sentMessages(ALICE).single()

        app.report(envelope.messageId, SendState.AWAITING_ACK)
        assertEquals(MessageStatus.SENT, app.statusOf(chat))
        app.report(envelope.messageId, SendState.DELIVERED)
        assertEquals(MessageStatus.DELIVERED, app.statusOf(chat))
        app.receive(ALICE, Payload.Read(listOf(app.onlyMessage(chat).id)), "r1")
        assertEquals(MessageStatus.READ, app.statusOf(chat))
    }

    @Test
    fun lateUpdateNeverMovesBackwards() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        val id = app.sentMessages(ALICE).single().messageId
        app.report(id, SendState.DELIVERED)
        app.report(id, SendState.AWAITING_ACK)
        app.report(id, SendState.UNCONFIRMED)
        assertEquals(MessageStatus.DELIVERED, app.statusOf(chat))
    }

    @Test
    fun missingSessionStartsHandshakeThenSends() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        val chat = app.conversations.openPersonal(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        assertEquals(1, app.sentHandshakes(ALICE).size)
        assertTrue(app.sentMessages(ALICE).isEmpty())

        app.answerHandshake(ALICE)
        assertTrue(app.sentTo(ALICE).any { it is Payload.Text && it.body == "hi" })
        assertTrue(Payload.Profile("Me") in app.sentTo(ALICE))
    }

    @Test
    fun sessionLostAgainAfterHandshakeFails() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        val chat = app.conversations.openPersonal(ALICE)
        app.identity.encryptError = IdentityException.NoSession()
        app.chat.send(chat, "hi")
        app.settle()
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
        app.answerHandshake(ALICE)
        assertEquals(MessageStatus.FAILED, app.statusOf(chat))
    }

    @Test
    fun otherEncryptionErrorFailsAtOnceAndCanBeRetried() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.identity.encryptError = IdentityException.BadPacket()
        app.chat.send(chat, "hi")
        app.settle()
        assertEquals(MessageStatus.FAILED, app.statusOf(chat))

        app.identity.encryptError = null
        app.chat.retry(app.onlyMessage(chat).id)
        app.settle()
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
        assertEquals(1, app.sentMessages(ALICE).size)
    }

    @Test
    fun fullQueueKeepsMessagePendingAndTriesLater() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.mesh.sendResult = SendResult.QueueFull
        app.chat.send(chat, "hi")
        app.settle()
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
        assertTrue(app.sentMessages(ALICE).isEmpty())

        app.mesh.sendResult = SendResult.Queued
        advanceTimeBy(31_000)
        app.settle()
        assertEquals(1, app.sentMessages(ALICE).size)
    }

    @Test
    fun returningPeerGetsExpiredMessageAgain() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        val first = app.sentMessages(ALICE).single()
        app.report(first.messageId, SendState.EXPIRED)
        assertEquals(MessageStatus.EXPIRED, app.statusOf(chat))

        app.mesh.showPeer(ALICE)
        app.settle()
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
        val second = app.sentMessages(ALICE).last()
        assertNotEquals(first.messageId, second.messageId)
        val chatIds = app.sentTo(ALICE).filterIsInstance<Payload.Text>().map { it.chatMessageId }
        assertEquals(2, chatIds.size)
        assertEquals(1, chatIds.toSet().size)
    }

    @Test
    fun unconfirmedMessageWaitsForNewHandshake() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        app.report(app.sentMessages(ALICE).single().messageId, SendState.UNCONFIRMED)

        app.mesh.showPeer(ALICE)
        app.settle()
        assertEquals(1, app.sentHandshakes(ALICE).size)
        assertEquals(1, app.sentMessages(ALICE).size)
        app.answerHandshake(ALICE)
        assertEquals(2, app.sentTo(ALICE).filterIsInstance<Payload.Text>().size)
    }

    @Test
    fun nothingIsResentAfterADay() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        app.report(app.sentMessages(ALICE).single().messageId, SendState.EXPIRED)
        app.skew = 25 * HOUR
        app.mesh.showPeer(ALICE)
        app.settle()
        assertEquals(MessageStatus.EXPIRED, app.statusOf(chat))
        assertEquals(1, app.sentMessages(ALICE).size)

        app.chat.retry(app.onlyMessage(chat).id)
        app.settle()
        assertEquals(2, app.sentMessages(ALICE).size)
    }

    @Test
    fun handshakeIsRetriedWhenThePeerReturns() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        val chat = app.conversations.openPersonal(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        advanceTimeBy(20_000)
        app.settle()
        assertEquals(1, app.sentHandshakes(ALICE).size)

        app.mesh.showPeer(ALICE)
        app.settle()
        assertEquals(2, app.sentHandshakes(ALICE).size)
        assertEquals(MessageStatus.PENDING, app.statusOf(chat))
    }

    @Test
    fun unfinishedSendExpiresAfterADay() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        val chat = app.conversations.openPersonal(ALICE)
        app.chat.send(chat, "hi")
        app.settle()
        app.skew = 25 * HOUR
        app.outgoing.expireOld()
        assertEquals(MessageStatus.EXPIRED, app.statusOf(chat))
    }

    @Test
    fun restartSubmitsOnlyWhatMeshNeverGot() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "already handed over")
        app.settle()
        app.mesh.sendResult = SendResult.Unavailable
        app.chat.send(chat, "still waiting")
        app.settle()

        app.mesh.sendResult = SendResult.Queued
        app.outbox.flushAll()
        app.settle()
        val bodies = app.sentTo(ALICE).filterIsInstance<Payload.Text>().map { it.body }
        assertEquals(listOf("already handed over", "still waiting"), bodies)
    }

    @Test
    fun deletingAPendingMessageCancelsIt() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.chat.send(chat, "oops")
        app.settle()
        val envelope = app.sentMessages(ALICE).single()
        app.chat.deleteMessage(ME, app.onlyMessage(chat).id)
        app.settle()
        assertEquals(listOf(envelope.messageId), app.mesh.cancelled.toList())
        assertTrue(app.messagesIn(chat).isEmpty())
    }

    @Test
    fun tooLongOrEmptyTextIsNotSent() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        assertFalse(app.chat.send(chat, "   "))
        assertFalse(app.chat.send(chat, "é".repeat(1_501)))
        assertTrue(app.chat.send(chat, "é".repeat(1_500)))
    }
}
