package com.example.ripple.mesh

internal enum class Radio { BLE, WIFI_DIRECT }
internal enum class LinkPhase { DISCOVERED, CONNECTING, VERIFYING, ACTIVE, DISCONNECTED }

/** One connection. The adapter serializes writes and reports full-frame completion. */
internal interface LinkPort {
    val healthy: Boolean
    fun write(frame: ByteArray): Boolean
    fun close()
}

/** Identity supplies fresh nonces and binds both HELLO bodies to the proof. */
internal interface LinkIdentity {
    fun freshNonce(): ByteArray
    fun prove(localHello: ByteArray, remoteHello: ByteArray): ByteArray
    fun verify(localHello: ByteArray, remoteHello: ByteArray, proof: ByteArray): Boolean
}

/** Serialize events per node. Call tick at setup deadlines using the same monotonic clock. */
internal class PeerLinks(
    localId: ByteArray,
    private val flags: Int,
    private val identity: LinkIdentity,
    private val monotonicMillis: () -> Long,
) {
    private val node = localId.copyOf()
    private val sessions = mutableSetOf<Session>()

    init {
        require(node.size == 16 && flags in 0..7)
    }

    inner class Session internal constructor(
        val endpoint: String,
        val radio: Radio,
        private val initiatedHere: Boolean,
        private val port: LinkPort,
    ) {
        var phase = LinkPhase.DISCOVERED
            private set
        private var started = 0L
        private var hello = byteArrayOf()
        private var remote = byteArrayOf()
        private var rank = ""
        internal var peerId = ""
            private set
        internal val pending get() = phase == LinkPhase.CONNECTING || phase == LinkPhase.VERIFYING
        internal val usable get() = phase == LinkPhase.ACTIVE && port.healthy

        fun connect(): Boolean {
            tick()
            if (phase != LinkPhase.DISCOVERED) return false
            if (sessions.count { it.pending } >= 4) return false
            if (sessions.any { it.pending && it.endpoint == endpoint && it.radio == radio }) return false
            sessions.add(this)
            phase = LinkPhase.CONNECTING
            started = monotonicMillis()
            return true
        }

        internal fun checkDeadline(now: Long) {
            if (pending && now - started >= 30_000L) disconnect()
        }

        fun connected() {
            checkDeadline(monotonicMillis())
            if (phase != LinkPhase.CONNECTING) return
            phase = LinkPhase.VERIFYING
            started = monotonicMillis()
            handshake {
                val nonce = identity.freshNonce()
                require(nonce.size == 16)
                hello = node + flags.toByte() + nonce
                sendControl(Kind.HELLO, hello)
            }
        }

        private fun sendControl(kind: Kind, body: ByteArray) {
            val frame = PacketCodec.encode(Packet.Control(kind, body), 0)
            check(port.write(frame))
        }

        private inline fun handshake(action: () -> Unit) {
            try {
                action()
                checkDeadline(monotonicMillis())
            } catch (error: Exception) {
                disconnect()
                if (error is kotlin.coroutines.cancellation.CancellationException) throw error
            }
        }

        /** Handshake frames stay here. Only verified application traffic reaches the caller. */
        fun receive(frame: ByteArray, nowSeconds: Long): Packet? {
            checkDeadline(monotonicMillis())
            if (phase == LinkPhase.ACTIVE) {
                val packet = try {
                    PacketCodec.decode(frame, true, nowSeconds)
                } catch (_: IllegalArgumentException) {
                    disconnect()
                    return null
                }
                if (packet.kind != Kind.HELLO && packet.kind != Kind.AUTH) return packet
                disconnect()
                return null
            }
            if (phase != LinkPhase.VERIFYING) return null
            handshake {
                val packet = PacketCodec.decode(frame, false, nowSeconds) as Packet.Control
                when (packet.kind) {
                    Kind.HELLO -> {
                        require(remote.isEmpty())
                        remote = packet.body
                        require(!remote.copyOfRange(0, 16).contentEquals(node))
                        sendControl(Kind.AUTH, identity.prove(hello.copyOf(), remote.copyOf()))
                    }
                    Kind.AUTH -> {
                        require(remote.isNotEmpty())
                        require(identity.verify(hello.copyOf(), remote.copyOf(), packet.body))
                        checkDeadline(monotonicMillis())
                        if (phase == LinkPhase.VERIFYING) activate()
                    }
                    else -> error("Unexpected handshake frame")
                }
            }
            return null
        }

        private fun activate() {
            peerId = remote.copyOfRange(0, 16).toHexString()
            val initiator = if (initiatedHere) hello else remote
            // Fixed-width hexadecimal preserves unsigned byte ordering.
            rank = initiator.copyOfRange(17, 33).toHexString() +
                initiator.copyOfRange(0, 16).toHexString()
            val previous = sessions.firstOrNull {
                it.phase == LinkPhase.ACTIVE && it.peerId == peerId && it.radio == radio
            }
            if (previous != null && previous.rank <= rank) {
                disconnect()
                return
            }
            previous?.disconnect()
            phase = LinkPhase.ACTIVE
        }

        internal fun write(frame: ByteArray): Boolean {
            if (!usable) return false
            try {
                if (port.write(frame.copyOf())) return true
            } catch (error: Exception) {
                if (error is kotlin.coroutines.cancellation.CancellationException) throw error
            }
            disconnect()
            return false
        }

        fun disconnect() {
            if (phase == LinkPhase.DISCONNECTED) return
            phase = LinkPhase.DISCONNECTED
            sessions.remove(this)
            port.close()
        }
    }

    fun tick() {
        val now = monotonicMillis()
        sessions.toList().forEach { it.checkDeadline(now) }
    }

    fun neighbours(): List<Neighbour> = sessions.filter { it.phase == LinkPhase.ACTIVE }
        .groupBy { it.peerId }
        .map { (id, links) -> Neighbour(id.hexToByteArray(), links.any { it.usable }) }

    /** F7 already encoded this hop. Retry its exact bytes on the other verified radio. */
    fun send(write: Write): Boolean {
        val links = sessions.filter { it.peerId == write.peer.node && it.usable }
        val wifi = links.firstOrNull { it.radio == Radio.WIFI_DIRECT }
        if (wifi?.write(write.frame) == true) return true
        return links.firstOrNull { it.radio == Radio.BLE }?.write(write.frame) == true
    }
}
