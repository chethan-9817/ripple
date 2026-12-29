package com.example.ripple.service

import com.example.ripple.model.PeerId

class PublicKeys(val peerId: PeerId, val ed25519: ByteArray, val x25519: ByteArray)

/** The peer behind a finished handshake. [userId] comes from its certificate. */
data class SecureSession(val peerId: PeerId, val userId: String)

/** A step can produce bytes to send back, a ready session, or both. */
class HandshakeResult(val reply: ByteArray?, val session: SecureSession?)

sealed class IdentityException(message: String) : Exception(message) {
    /** No usable session. A new handshake may fix it. */
    class NoSession : IdentityException("No secure session")
    class BadPacket : IdentityException("Packet could not be verified")
    class HandshakeFailed : IdentityException("Handshake failed")
    class Unavailable : IdentityException("Identity service is not available")
}

/** All calls may throw [IdentityException]. */
interface IdentityService {
    suspend fun getPublicKeys(): PublicKeys
    suspend fun createEnrollmentProof(challenge: ByteArray, serverPublicKey: ByteArray): ByteArray
    suspend fun enrollIdentity(certificate: ByteArray): PeerId

    suspend fun initiateHandshake(peerId: PeerId): ByteArray
    suspend fun processHandshake(peerId: PeerId, payload: ByteArray): HandshakeResult
    suspend fun encryptPacket(peerId: PeerId, aad: ByteArray, plaintext: ByteArray): ByteArray
    suspend fun decryptPacket(peerId: PeerId, aad: ByteArray, ciphertext: ByteArray): ByteArray
    suspend fun clearSession(peerId: PeerId)

    /** Deletes the keys and certificate. The next use creates a new identity. */
    suspend fun deleteStoredIdentity()
}

object PacketAad {
    const val PROTOCOL_VERSION: Byte = 1

    /** Sender PeerID, then receiver PeerID, then the protocol version. */
    fun of(sender: PeerId, receiver: PeerId): ByteArray =
        sender.toBytes() + receiver.toBytes() + byteArrayOf(PROTOCOL_VERSION)
}
