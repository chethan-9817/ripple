package com.example.ripple.service

import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class EnvelopeKind { HANDSHAKE, MESSAGE }

class Envelope(
    val messageId: String,
    val sourceId: PeerId,
    val destinationId: PeerId,
    val kind: EnvelopeKind,
    val payload: ByteArray,
)

data class MeshPeer(
    val peerId: PeerId,
    val reachability: Reachability,
    val hops: Int? = null,
    val lastSeen: Long? = null,
)

enum class RadioState { Ready, Unsupported, RadioOff, PermissionRequired }

enum class SendState { QUEUED, AWAITING_ACK, DELIVERED, UNCONFIRMED, EXPIRED, CANCELLED }

data class DeliveryUpdate(val messageId: String, val state: SendState)

sealed interface SendResult {
    data object Queued : SendResult

    /** Mesh cannot take more envelopes now. Try again later. */
    data object QueueFull : SendResult

    /** Mesh is not running or does not exist in this build. */
    data object Unavailable : SendResult
}

enum class DeliveryDecision { Accepted, AlreadyAccepted, Rejected }

fun interface DeliverySink {
    /** Must save the envelope's content before returning Accepted. */
    suspend fun onEnvelope(envelope: Envelope): DeliveryDecision
}

interface MeshService {
    val radioState: StateFlow<RadioState>
    val peers: StateFlow<List<MeshPeer>>
    val deliveryStates: Flow<DeliveryUpdate>

    fun setDeliverySink(sink: DeliverySink)
    suspend fun start()
    suspend fun stop()
    suspend fun discover()

    /** Submitting the same messageId twice must queue it only once. */
    suspend fun send(envelope: Envelope): SendResult
    suspend fun cancel(messageId: String)
}
