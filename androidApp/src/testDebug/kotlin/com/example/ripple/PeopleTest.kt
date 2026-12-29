package com.example.ripple

import com.example.ripple.domain.ContactCode
import com.example.ripple.domain.Payload
import com.example.ripple.model.Reachability
import com.example.ripple.model.RequestState
import com.example.ripple.model.ScanResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PeopleTest {
    @Test
    fun nearbyIsSortedAndLeavesOutTheAiPc() = runTest {
        val app = TestApp(this).also { it.start() }
        app.mesh.showPeer(CAROL, Reachability.UNKNOWN)
        app.mesh.showPeer(BOB, Reachability.MULTI_HOP, hops = 3)
        app.mesh.showPeer(AI_PC)
        app.mesh.showPeer(ALICE)
        app.settle()
        assertEquals(listOf(ALICE, BOB, CAROL), app.directory.nearby.first().map { it.peerId })
        assertEquals(3, app.directory.nearby.first()[1].hops)
        assertTrue(app.directory.aiReachable.first())
    }

    @Test
    fun lastSeenIsSavedWhenAPeerLeaves() = runTest {
        val app = TestApp(this).also { it.start() }
        app.mesh.showPeer(ALICE)
        app.settle()
        app.skew = HOUR
        app.mesh.hidePeer(ALICE)
        app.settle()
        assertEquals(app.clock.now(), app.contacts.get(ALICE)?.lastSeen)
    }

    @Test
    fun peerNameReplacesTheShortId() = runTest {
        val app = TestApp(this).also { it.start() }
        assertEquals(ALICE.shortId(), app.directory.observe(ALICE).first().name)
        app.receive(ALICE, Payload.Profile("Alice"), "e1")
        assertEquals("Alice", app.directory.observe(ALICE).first().name)
        app.contactActions.rename(ALICE, "Ally")
        app.receive(ALICE, Payload.Profile("Alice Two"), "e2")
        assertEquals("Ally", app.directory.observe(ALICE).first().name)
    }

    @Test
    fun knownUserWithANewPeerIdIsFlaggedAfterTheHandshake() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        app.answerHandshake(ALICE, "alice")
        app.answerHandshake(BOB, "alice")
        assertEquals(ALICE, app.contacts.get(BOB)?.previousPeerId)
        app.contactActions.scan(ContactCode.encode(BOB), BOB)
        assertNull(app.contacts.get(BOB)?.previousPeerId)
    }

    @Test
    fun scanning() = runTest {
        val app = TestApp(this).also { it.start() }
        app.contacts.add(ALICE)
        val scan = app.contactActions
        assertEquals(ScanResult.NOT_A_RIPPLE_CODE, scan.scan("https://example.com", ALICE).result)
        assertEquals(ScanResult.OWN_CODE, scan.scan(ContactCode.encode(ME), null).result)
        assertEquals(ScanResult.MISMATCH, scan.scan(ContactCode.encode(BOB), ALICE).result)
        assertEquals(false, app.contacts.get(ALICE)?.verified)
        assertEquals(ScanResult.VERIFIED, scan.scan(ContactCode.encode(ALICE), ALICE).result)
        assertEquals(true, app.contacts.get(ALICE)?.verified)
        assertEquals(ScanResult.CONTACT_ADDED, scan.scan(ContactCode.encode(CAROL), null).result)
        assertEquals(RequestState.ACCEPTED, app.contacts.get(CAROL)?.requestState)
    }

    @Test
    fun deletingAContactDeletesTheChat() = runTest {
        val app = TestApp(this).also { it.start() }
        val chat = app.chatWith(ALICE)
        app.receive(ALICE, Payload.Text("m1", null, 1, "hi"), "e1")
        assertNotNull(app.conversations.observe(chat).first())
        app.contactActions.delete(ALICE)
        assertNull(app.conversations.observe(chat).first())
        assertTrue(app.messagesIn(chat).isEmpty())
    }

    @Test
    fun newNameGoesToContactsInRange() = runTest {
        val app = TestApp(this).also { it.start() }
        app.chatWith(ALICE)
        app.chatWith(BOB)
        app.mesh.showPeer(ALICE)
        app.settle()
        app.contactActions.setOwnName("New Me")
        app.settle()
        assertEquals(listOf<Payload>(Payload.Profile("New Me")), app.sentTo(ALICE))
        assertTrue(app.sentTo(BOB).isEmpty())
        app.mesh.showPeer(BOB)
        app.settle()
        assertEquals(listOf<Payload>(Payload.Profile("New Me")), app.sentTo(BOB))
    }
}
