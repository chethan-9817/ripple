package com.example.ripple.mesh

import kotlin.test.*

class PeerLinksTest {
    private fun id(value: Int) = ByteArray(16) { value.toByte() }
    private var clock = 0L
    private var nonce = 1

    // Test-only transcript echo. Real authentication belongs to Identity.
    private val fake = object : LinkIdentity {
        override fun freshNonce() = id(nonce++)
        override fun prove(localHello: ByteArray, remoteHello: ByteArray) = localHello + remoteHello
        override fun verify(localHello: ByteArray, remoteHello: ByteArray, proof: ByteArray) =
            proof.contentEquals(remoteHello + localHello)
    }

    private val links = PeerLinks(id(1), 3, fake) { clock }

    private class Port : LinkPort {
        val frames = mutableListOf<ByteArray>()
        override var healthy = true
        var closed = false
        var fail = false
        override fun write(frame: ByteArray): Boolean {
            frames.add(frame.copyOf())
            if (fail) frame.fill(0)
            return !fail
        }
        override fun close() { closed = true }
    }

    private fun control(kind: Kind, body: ByteArray) = PacketCodec.encode(Packet.Control(kind, body), 100)

    private fun active(port: Port, radio: Radio, initiated: Boolean = true, remoteNonce: Int = 9): PeerLinks.Session {
        val session = links.Session("phone", radio, initiated, port)
        assertTrue(session.connect())
        session.connected()
        val hello = (PacketCodec.decode(port.frames.first(), false, 100) as Packet.Control).body
        val remote = id(2) + 3.toByte() + id(remoteNonce)
        session.receive(control(Kind.HELLO, remote), 100)
        assertContentEquals(control(Kind.AUTH, hello + remote), port.frames.last())
        session.receive(control(Kind.AUTH, remote + hello), 100)
        return session
    }

    @Test fun bothEndsVerifyBeforeExposingTraffic() {
        val other = PeerLinks(id(2), 3, fake) { clock }
        val a = Port()
        val b = Port()
        val first = links.Session("B", Radio.BLE, true, a)
        val second = other.Session("A", Radio.BLE, false, b)
        for (session in listOf(first, second)) {
            assertTrue(session.connect())
            session.connected()
        }
        first.receive(b.frames.first(), 100)
        second.receive(a.frames.first(), 100)
        assertTrue(links.neighbours().isEmpty())
        assertTrue(other.neighbours().isEmpty())
        first.receive(b.frames.last(), 100)
        second.receive(a.frames.last(), 100)
        assertEquals(id(2).toHexString(), links.neighbours().single().node)
        assertEquals(id(1).toHexString(), other.neighbours().single().node)
        assertEquals(Kind.PING, second.receive(control(Kind.PING, ByteArray(4)), 100)?.kind)
    }

    @Test fun rejectsInvalidSetupAndIgnoresLateCallbacks() {
        val hello = control(Kind.HELLO, id(2) + 3.toByte() + id(9))
        val auth = control(Kind.AUTH, byteArrayOf(42))
        for (sequence in listOf(listOf(hello, auth), listOf(auth), listOf(hello, hello),
            listOf(hello.copyOf().also { it[4] = 2 }), listOf(control(Kind.PING, ByteArray(4))))) {
            val port = Port()
            val session = links.Session("B", Radio.BLE, true, port)
            assertTrue(session.connect())
            session.connected()
            sequence.forEach { session.receive(it, 100) }
            session.connected()
            assertTrue(port.closed)
            assertEquals(LinkPhase.DISCONNECTED, session.phase)
            assertTrue(links.neighbours().isEmpty())
        }
    }

    @Test fun limitsPendingSessionsAndTimesEachPhaseSeparately() {
        fun session(name: String, radio: Radio = Radio.BLE) = links.Session(name, radio, true, Port())
        val first = session("B")
        assertTrue(first.connect())
        assertFalse(session("B").connect())
        assertTrue(session("B", Radio.WIFI_DIRECT).connect())
        assertTrue(session("C").connect())
        assertTrue(session("D").connect())
        assertFalse(session("E").connect())
        clock = 29_999
        first.connected()
        clock = 30_000
        links.tick()
        assertEquals(LinkPhase.VERIFYING, first.phase)
        assertTrue(session("C").connect())
        clock = 59_999
        links.tick()
        assertEquals(LinkPhase.DISCONNECTED, first.phase)
    }

    @Test fun lowerInitiatorNonceThenIdWins() {
        val incoming = active(Port(), Radio.BLE, false, 255)
        val local = active(Port(), Radio.BLE)
        assertEquals(LinkPhase.DISCONNECTED, incoming.phase)
        val tie = active(Port(), Radio.BLE, false, 2)
        assertEquals(LinkPhase.DISCONNECTED, tie.phase)
        assertEquals(LinkPhase.ACTIVE, local.phase)
        assertEquals(1, links.neighbours().size)
    }

    @Test fun failedWifiRetriesIdenticalRouterFrameOnBle() {
        val wifi = Port()
        val ble = Port()
        active(ble, Radio.BLE)
        active(wifi, Radio.WIFI_DIRECT)
        assertEquals(1, links.neighbours().size)
        val router = MeshRouter(id(1))
        val data = Packet.Routed(Kind.DATA, id(1), id(2), id(3), id(4), 100, 700, 4, byteArrayOf(42))
        val plan = router.route(data, 100, links.neighbours()) as Route.Forward
        val write = plan.writes.single()
        wifi.fail = true
        val sent = links.send(write)
        router.complete(plan.attempt, write, sent)
        assertTrue(sent)
        assertTrue(wifi.closed)
        assertContentEquals(wifi.frames.last(), ble.frames.last())
        val result = PacketCodec.decode(ble.frames.last(), true, 100) as Packet.Routed
        assertEquals(3, result.hopsLeft)
        assertContentEquals(id(4), result.attemptId)
        assertTrue(links.neighbours().single().writable)
        ble.fail = true
        assertFalse(links.send(write))
        assertTrue(links.neighbours().isEmpty())
    }

    @Test fun healthyWifiWinsAndUnhealthyWifiIsSkipped() {
        val wifi = Port()
        val ble = Port()
        active(ble, Radio.BLE)
        active(wifi, Radio.WIFI_DIRECT)
        val write = Write(links.neighbours().single(), control(Kind.PING, ByteArray(4)))
        assertTrue(links.send(write))
        assertEquals(2, ble.frames.size)
        wifi.healthy = false
        assertTrue(links.send(write))
        assertEquals(3, ble.frames.size)
        assertEquals(3, wifi.frames.size)
        ble.healthy = false
        assertFalse(links.neighbours().single().writable)
        assertFalse(links.send(write))
    }
}
