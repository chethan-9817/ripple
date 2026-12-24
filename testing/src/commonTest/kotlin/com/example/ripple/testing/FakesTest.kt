package com.example.ripple.testing

import kotlin.test.*

class FakesTest {
    @Test
    fun deliveryRequiresConnectionAndCopiesBytes() {
        val mesh = FakeMeshService()
        val id = Samples.desktop.id
        val bytes = byteArrayOf(42)
        assertFalse(mesh.connect("unknown"))
        assertFalse(mesh.send(id, bytes))
        assertTrue(mesh.connect(id))
        assertTrue(mesh.send(id, bytes))
        bytes[0] = 0
        assertContentEquals(byteArrayOf(42), mesh.receiveAt(id))
        assertNull(mesh.receiveAt(id))
        mesh.disconnect(id)
        assertFalse(mesh.send(id, bytes))
    }

    @Test
    fun customPeersAndTrustAreIndependent() {
        val mesh = FakeMeshService(listOf(Samples.phone))
        assertEquals(listOf(Samples.phone), mesh.discover())
        assertFalse(mesh.connect(Samples.desktop.id))
        assertFalse(FakeSecurityService().isTrusted(Samples.phone.id))
        assertTrue(FakeSecurityService(setOf(Samples.phone.id)).isTrusted(Samples.phone.id))
    }
}
