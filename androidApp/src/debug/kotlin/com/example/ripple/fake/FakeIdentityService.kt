package com.example.ripple.fake

import com.example.ripple.model.PeerId
import com.example.ripple.service.HandshakeResult
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.PublicKeys
import com.example.ripple.service.SecureSession
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Marks packets instead of encrypting them. It gives no security at all. */
object FakeCrypto {
    private val MARKER = "FAKE".encodeToByteArray()
    private const val HELLO = "HELLO:"
    private const val WELCOME = "WELCOME:"

    fun seal(aad: ByteArray, plaintext: ByteArray): ByteArray = MARKER + aad + plaintext

    fun open(aad: ByteArray, packet: ByteArray): ByteArray {
        val header = MARKER + aad
        if (packet.size < header.size || !packet.copyOf(header.size).contentEquals(header)) {
            throw IdentityException.BadPacket()
        }
        return packet.copyOfRange(header.size, packet.size)
    }

    fun hello(userId: String): ByteArray = (HELLO + userId).encodeToByteArray()
    fun welcome(userId: String): ByteArray = (WELCOME + userId).encodeToByteArray()

    fun isHello(payload: ByteArray): Boolean = payload.decodeToString().startsWith(HELLO)

    fun userIdFrom(payload: ByteArray): String {
        val text = payload.decodeToString()
        return when {
            text.startsWith(HELLO) -> text.removePrefix(HELLO)
            text.startsWith(WELCOME) -> text.removePrefix(WELCOME)
            else -> throw IdentityException.HandshakeFailed()
        }
    }
}

class FakeIdentityService(
    private val peerId: PeerId = DEFAULT_PEER_ID,
    private val userId: String = "demo-user",
) : IdentityService {
    private val sessions: MutableSet<PeerId> = ConcurrentHashMap.newKeySet()

    /** Peers for whom initiateHandshake was called, in order. */
    val handshakes = CopyOnWriteArrayList<PeerId>()
    val cleared = CopyOnWriteArrayList<PeerId>()

    /** When set, encryptPacket always throws this. */
    var encryptError: IdentityException? = null
    var identityDeleted = false
        private set

    fun hasSession(peerId: PeerId): Boolean = peerId in sessions
    fun openSession(peerId: PeerId) {
        sessions += peerId
    }
    fun dropSession(peerId: PeerId) {
        sessions -= peerId
    }

    override suspend fun getPublicKeys() = PublicKeys(peerId, ByteArray(32) { 1 }, ByteArray(32) { 2 })

    override suspend fun createEnrollmentProof(challenge: ByteArray, serverPublicKey: ByteArray): ByteArray =
        challenge.reversedArray()

    override suspend fun enrollIdentity(certificate: ByteArray): PeerId {
        identityDeleted = false
        return peerId
    }

    override suspend fun initiateHandshake(peerId: PeerId): ByteArray {
        handshakes += peerId
        return FakeCrypto.hello(userId)
    }

    override suspend fun processHandshake(peerId: PeerId, payload: ByteArray): HandshakeResult {
        val session = SecureSession(peerId, FakeCrypto.userIdFrom(payload))
        sessions += peerId
        val reply = if (FakeCrypto.isHello(payload)) FakeCrypto.welcome(userId) else null
        return HandshakeResult(reply, session)
    }

    override suspend fun encryptPacket(peerId: PeerId, aad: ByteArray, plaintext: ByteArray): ByteArray {
        encryptError?.let { throw it }
        if (peerId !in sessions) throw IdentityException.NoSession()
        return FakeCrypto.seal(aad, plaintext)
    }

    override suspend fun decryptPacket(peerId: PeerId, aad: ByteArray, ciphertext: ByteArray): ByteArray {
        if (peerId !in sessions) throw IdentityException.NoSession()
        return FakeCrypto.open(aad, ciphertext)
    }

    override suspend fun clearSession(peerId: PeerId) {
        cleared += peerId
        sessions -= peerId
    }

    override suspend fun deleteStoredIdentity() {
        sessions.clear()
        identityDeleted = true
    }

    companion object {
        /** Fixed, so the saved debug database still matches after a restart. */
        val DEFAULT_PEER_ID = PeerId("00112233445566778899aabbccddeeff")
    }
}
