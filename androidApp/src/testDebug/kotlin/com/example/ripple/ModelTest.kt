package com.example.ripple

import com.example.ripple.model.MessageStatus
import com.example.ripple.model.MessageStatus.DELIVERED
import com.example.ripple.model.MessageStatus.EXPIRED
import com.example.ripple.model.MessageStatus.FAILED
import com.example.ripple.model.MessageStatus.PENDING
import com.example.ripple.model.MessageStatus.READ
import com.example.ripple.model.MessageStatus.SENT
import com.example.ripple.model.MessageStatus.UNCONFIRMED
import com.example.ripple.model.PeerId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModelTest {
    @Test
    fun peerIdSurvivesBytes() {
        val id = PeerId("00ff10203040506070809001a2b3c4d5")
        assertEquals(id, PeerId.fromBytes(id.toBytes()))
        assertEquals(16, id.toBytes().size)
    }

    @Test
    fun peerIdRejectsBadText() {
        assertFailsWith<IllegalArgumentException> { PeerId("abc") }
        assertNull(PeerId.parseOrNull("not a peer id"))
    }

    @Test
    fun statusOnlyMovesForward() {
        assertTrue(PENDING.canMoveTo(SENT))
        assertTrue(UNCONFIRMED.canMoveTo(DELIVERED))
        assertTrue(DELIVERED.canMoveTo(READ))
        assertFalse(READ.canMoveTo(DELIVERED))
        assertFalse(DELIVERED.canMoveTo(UNCONFIRMED))
        assertFalse(SENT.canMoveTo(PENDING))
    }

    @Test
    fun onlyUnsuccessfulMessagesCanBeRetried() {
        assertEquals(listOf(FAILED, EXPIRED, UNCONFIRMED), MessageStatus.entries.filter { it.canRetry })
    }

    @Test
    fun combinedStatusIsTheLeastAdvanced() {
        assertEquals(PENDING, MessageStatus.combine(listOf(DELIVERED, PENDING, READ)))
        assertEquals(DELIVERED, MessageStatus.combine(listOf(DELIVERED, READ)))
        assertEquals(FAILED, MessageStatus.combine(listOf(UNCONFIRMED, FAILED)))
        assertNull(MessageStatus.combine(emptyList()))
    }
}
