package com.example.ripple

import com.example.ripple.domain.Payload
import com.example.ripple.model.Conversation
import com.example.ripple.model.GroupState
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import com.example.ripple.service.DeliveryDecision.Accepted
import com.example.ripple.service.DeliveryDecision.Rejected
import com.example.ripple.service.SendState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class GroupTest {
    private suspend fun TestApp.startWithFriends() {
        start()
        listOf(ALICE, BOB, CAROL).forEach { chatWith(it) }
    }

    private suspend fun TestApp.createGroup(one: PeerId, two: PeerId): String =
        assertNotNull(groupActions.create("Team", listOf(one, two))).also { settle() }

    private fun update(
        version: Long,
        adminId: PeerId = ALICE,
        members: List<PeerId> = listOf(ALICE, ME, BOB),
        name: String = "Team",
    ) = Payload.GroupUpdate("g1", name, adminId, members, version)

    private fun TestApp.updatesTo(peerId: PeerId) = sentTo(peerId).filterIsInstance<Payload.GroupUpdate>()

    @Test
    fun creatingTellsEveryMember() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val id = app.createGroup(ALICE, BOB)
        val expected = Payload.GroupUpdate(id, "Team", ME, listOf(ME, ALICE, BOB), 1)
        assertEquals(listOf(expected), app.updatesTo(ALICE))
        assertEquals(listOf(expected), app.updatesTo(BOB))
    }

    @Test
    fun removedMemberIsToldAndGetsNoMoreMessages() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val id = app.createGroup(ALICE, BOB)
        assertTrue(app.groupActions.removeMember(id, BOB))
        app.chat.send(Conversation.groupId(id), "without bob")
        app.settle()
        assertEquals(listOf(ME, ALICE), app.updatesTo(BOB).last().members)
        assertEquals(2, app.updatesTo(BOB).last().version)
        assertTrue(app.sentTo(BOB).none { it is Payload.Text })
        assertTrue(app.sentTo(ALICE).any { it is Payload.Text })
    }

    @Test
    fun deliveredOnlyWhenEveryoneHasIt() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val chat = Conversation.groupId(app.createGroup(ALICE, BOB))
        app.chat.send(chat, "hi all")
        app.settle()
        val toAlice = app.sentMessages(ALICE).last().messageId
        val toBob = app.sentMessages(BOB).last().messageId
        assertTrue(toAlice != toBob)

        app.report(toAlice, SendState.DELIVERED)
        app.report(toBob, SendState.AWAITING_ACK)
        assertEquals(MessageStatus.SENT, app.statusOf(chat))
        app.report(toBob, SendState.DELIVERED)
        assertEquals(MessageStatus.DELIVERED, app.statusOf(chat))
    }

    @Test
    fun removingTheLastWaitingMemberCompletesTheMessage() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val id = app.createGroup(ALICE, BOB)
        val chat = Conversation.groupId(id)
        app.chat.send(chat, "hi all")
        app.settle()
        app.report(app.sentMessages(ALICE).last().messageId, SendState.DELIVERED)
        app.groupActions.removeMember(id, BOB)
        assertEquals(MessageStatus.DELIVERED, app.statusOf(chat))
    }

    @Test
    fun unknownGroupMustComeFromItsAdminAndIncludeUs() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        assertEquals(Rejected, app.receive(BOB, update(1), "e1"))
        assertEquals(Rejected, app.receive(ALICE, update(1, members = listOf(ALICE, BOB)), "e2"))
        assertNull(app.groups.get("g1"))
        assertEquals(Accepted, app.receive(ALICE, update(1), "e3"))
        assertEquals(GroupState.ACTIVE, app.groups.get("g1")?.state)
    }

    @Test
    fun onlyTheAdminCanUpdateAndOldVersionsAreIgnored() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        app.receive(ALICE, update(5, name = "Five"), "e1")
        assertEquals(Rejected, app.receive(BOB, update(6, adminId = BOB, name = "Stolen"), "e2"))
        assertEquals(Accepted, app.receive(ALICE, update(4, name = "Four"), "e3"))
        assertEquals("Five", app.groups.get("g1")?.name)
        assertEquals(Accepted, app.receive(ALICE, update(6, name = "Six"), "e4"))
        assertEquals("Six", app.groups.get("g1")?.name)
    }

    @Test
    fun groupTextNeedsACurrentMember() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        app.receive(ALICE, update(1), "e1")
        val text = Payload.Text("m1", "g1", 1, "hello")
        assertEquals(Rejected, app.receive(CAROL, text, "e2"))
        assertEquals(Accepted, app.receive(BOB, text, "e3"))
        assertEquals("hello", app.onlyMessage(Conversation.groupId("g1")).body)
        assertEquals("Team", app.notified.single().title)
    }

    @Test
    fun beingRemovedStopsSending() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        app.receive(ALICE, update(1), "e1")
        app.receive(ALICE, update(2, members = listOf(ALICE, BOB)), "e2")
        assertEquals(GroupState.REMOVED, app.groups.get("g1")?.state)
        assertFalse(app.chat.send(Conversation.groupId("g1"), "still here?"))
        assertEquals(Accepted, app.receive(ALICE, update(3), "e3"))
        assertEquals(GroupState.ACTIVE, app.groups.get("g1")?.state)
    }

    @Test
    fun leavingAsksTheAdmin() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        app.receive(ALICE, update(1), "e1")
        assertTrue(app.groupActions.leave("g1"))
        app.settle()
        assertEquals(listOf<Payload>(Payload.GroupLeave("g1")), app.sentTo(ALICE))
        assertTrue(app.sentTo(BOB).isEmpty())

        // Alice hands over to Bob before handling it, so Bob is asked too.
        app.receive(ALICE, update(2, adminId = BOB, members = listOf(ME, BOB)), "e2")
        assertEquals(listOf<Payload>(Payload.GroupLeave("g1")), app.sentTo(BOB))
        assertEquals(GroupState.LEAVING, app.groups.get("g1")?.state)
    }

    @Test
    fun adminRemovesWhoeverLeaves() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val id = app.createGroup(ALICE, BOB)
        assertEquals(Accepted, app.receive(ALICE, Payload.GroupLeave(id), "e1"))
        assertEquals(listOf(ME, BOB), app.groups.get(id)?.members)
        assertEquals(listOf(ME, BOB), app.updatesTo(ALICE).last().members)
        assertEquals(2, app.updatesTo(BOB).last().version)
    }

    @Test
    fun leaveIsRefusedWhenWeAreNotAdmin() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        app.receive(ALICE, update(1), "e1")
        assertEquals(Rejected, app.receive(BOB, Payload.GroupLeave("g1"), "e2"))
        assertEquals(3, app.groups.get("g1")?.members?.size)
    }

    @Test
    fun leavingAdminHandsOverToTheNextMember() = runTest {
        val app = TestApp(this).also { it.startWithFriends() }
        val id = app.createGroup(ALICE, BOB)
        app.groupActions.leave(id)
        app.settle()
        val last = app.updatesTo(BOB).last()
        assertEquals(ALICE, last.adminId)
        assertEquals(listOf(ALICE, BOB), last.members)
        assertEquals(GroupState.REMOVED, app.groups.get(id)?.state)
        assertFalse(app.groupActions.rename(id, "Mine"))
    }
}
