package com.example.ripple.fake

import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.service.DeliveryDecision
import com.example.ripple.service.DeliverySink
import com.example.ripple.service.DeliveryUpdate
import com.example.ripple.service.Envelope
import com.example.ripple.service.MeshPeer
import com.example.ripple.service.MeshService
import com.example.ripple.service.RadioState
import com.example.ripple.service.SendResult
import com.example.ripple.service.SendState
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Mesh without radios. Tests drive it by hand. With [autoDeliver] on it reports
 * delivery by itself while the recipient is in range.
 */
class FakeMeshService(private val scope: CoroutineScope) : MeshService {
    override val radioState = MutableStateFlow(RadioState.Ready)
    override val peers = MutableStateFlow<List<MeshPeer>>(emptyList())

    private val updates = MutableSharedFlow<DeliveryUpdate>(extraBufferCapacity = 256)
    override val deliveryStates: Flow<DeliveryUpdate> = updates

    var autoDeliver = false
    var sendResult: SendResult = SendResult.Queued

    /** Called when an envelope reaches a simulated peer. Needs [autoDeliver]. */
    var onDelivered: suspend (Envelope) -> Unit = {}

    /** Called when Mesh goes from stopped to started. */
    var onStarted: () -> Unit = {}

    val sent = CopyOnWriteArrayList<Envelope>()
    val cancelled = CopyOnWriteArrayList<String>()

    @Volatile
    var started = false
        private set

    @Volatile
    private var sink: DeliverySink? = null
    private val deliveries = ConcurrentHashMap<String, Job>()

    override fun setDeliverySink(sink: DeliverySink) {
        this.sink = sink
    }

    override suspend fun start() {
        if (started) return
        started = true
        onStarted()
    }

    override suspend fun stop() {
        started = false
        deliveries.values.forEach { it.cancel() }
        deliveries.clear()
        peers.value = emptyList()
    }

    override suspend fun discover() = Unit

    override suspend fun send(envelope: Envelope): SendResult {
        val result = sendResult
        if (result == SendResult.Queued) {
            sent += envelope
            if (autoDeliver) deliveries[envelope.messageId] = scope.launch { deliver(envelope) }
        }
        return result
    }

    override suspend fun cancel(messageId: String) {
        cancelled += messageId
        deliveries.remove(messageId)?.cancel()
        updates.emit(DeliveryUpdate(messageId, SendState.CANCELLED))
    }

    /** Reports a delivery state, as the real mesh would. */
    suspend fun report(messageId: String, state: SendState) {
        updates.emit(DeliveryUpdate(messageId, state))
    }

    /** Hands an incoming envelope to the app. */
    suspend fun receive(envelope: Envelope): DeliveryDecision =
        checkNotNull(sink) { "No DeliverySink registered" }.onEnvelope(envelope)

    fun showPeer(peerId: PeerId, reachability: Reachability = Reachability.DIRECT, hops: Int? = null) {
        val peer = MeshPeer(peerId, reachability, hops, System.currentTimeMillis())
        peers.update { list -> list.filterNot { it.peerId == peerId } + peer }
    }

    fun hidePeer(peerId: PeerId) {
        peers.update { list -> list.filterNot { it.peerId == peerId } }
    }

    private suspend fun deliver(envelope: Envelope) {
        report(envelope.messageId, SendState.QUEUED)
        val inRange = withTimeoutOrNull(EXPIRY_MILLIS) {
            peers.first { list ->
                list.any { it.peerId == envelope.destinationId && it.reachability != Reachability.UNKNOWN }
            }
        }
        if (inRange == null) {
            report(envelope.messageId, SendState.EXPIRED)
        } else {
            delay(STEP_MILLIS)
            report(envelope.messageId, SendState.AWAITING_ACK)
            delay(STEP_MILLIS)
            report(envelope.messageId, SendState.DELIVERED)
            onDelivered(envelope)
        }
        deliveries.remove(envelope.messageId)
    }

    private companion object {
        const val EXPIRY_MILLIS = 10 * 60 * 1000L
        const val STEP_MILLIS = 400L
    }
}
