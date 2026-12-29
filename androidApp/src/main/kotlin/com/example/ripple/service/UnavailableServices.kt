package com.example.ripple.service

import com.example.ripple.model.PeerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** Stand-ins for release builds until the other teams' libraries are ready. */
class UnavailableMeshService : MeshService {
    override val radioState: StateFlow<RadioState> = MutableStateFlow(RadioState.Unsupported)
    override val peers: StateFlow<List<MeshPeer>> = MutableStateFlow(emptyList())
    override val deliveryStates: Flow<DeliveryUpdate> = emptyFlow()

    override fun setDeliverySink(sink: DeliverySink) = Unit
    override suspend fun start() = Unit
    override suspend fun stop() = Unit
    override suspend fun discover() = Unit
    override suspend fun send(envelope: Envelope): SendResult = SendResult.Unavailable
    override suspend fun cancel(messageId: String) = Unit
}

class UnavailableIdentityService : IdentityService {
    override suspend fun getPublicKeys(): PublicKeys = unavailable()
    override suspend fun createEnrollmentProof(challenge: ByteArray, serverPublicKey: ByteArray): ByteArray =
        unavailable()
    override suspend fun enrollIdentity(certificate: ByteArray): PeerId = unavailable()
    override suspend fun initiateHandshake(peerId: PeerId): ByteArray = unavailable()
    override suspend fun processHandshake(peerId: PeerId, payload: ByteArray): HandshakeResult = unavailable()
    override suspend fun encryptPacket(peerId: PeerId, aad: ByteArray, plaintext: ByteArray): ByteArray =
        unavailable()
    override suspend fun decryptPacket(peerId: PeerId, aad: ByteArray, ciphertext: ByteArray): ByteArray =
        unavailable()
    override suspend fun clearSession(peerId: PeerId) = Unit
    override suspend fun deleteStoredIdentity() = Unit

    private fun unavailable(): Nothing = throw IdentityException.Unavailable()
}
