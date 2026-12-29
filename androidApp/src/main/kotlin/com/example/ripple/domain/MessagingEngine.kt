package com.example.ripple.domain

import com.example.ripple.AppConfig
import com.example.ripple.data.ContactRepository
import com.example.ripple.data.OutgoingStore
import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.service.DeliverySink
import com.example.ripple.service.MeshPeer
import com.example.ripple.service.MeshService
import com.example.ripple.service.SecureSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Connects Mesh events to the send and receive code. Started once per process. */
class MessagingEngine(
    private val mesh: MeshService,
    private val sink: DeliverySink,
    private val sessions: SessionManager,
    private val outbox: Outbox,
    private val outgoing: OutgoingStore,
    private val contacts: ContactRepository,
    private val clock: AppClock,
    private val config: AppConfig,
    private val scope: CoroutineScope,
) {
    fun start() {
        sessions.onSessionReady = ::onSessionReady
        mesh.setDeliverySink(sink)
        scope.launch {
            mesh.deliveryStates.collect { outgoing.applyMeshState(it.messageId, it.state) }
        }
        scope.launch { watchPeers() }
        scope.launch {
            while (isActive) {
                outgoing.expireOld()
                val inRange = mesh.peers.value.inRange()
                outgoing.waitingPeers().filter { it in inRange }.forEach { outbox.flush(it) }
                delay(MAINTENANCE_MILLIS)
            }
        }
    }

    private suspend fun watchPeers() {
        var before = emptySet<PeerId>()
        mesh.peers.collect { peers ->
            val now = peers.inRange()
            val appeared = now - before
            val gone = before - now
            before = now
            // Nobody is signed in, for example right after a wipe, so save nothing.
            if (outgoing.me() == null) return@collect
            (appeared + gone).forEach { contacts.setLastSeen(it, clock.now()) }
            appeared.forEach { peerId ->
                outbox.resend(outgoing.prepareResend(peerId))
                outbox.flush(peerId)
            }
        }
    }

    private suspend fun onSessionReady(session: SecureSession) {
        val peerId = session.peerId
        // The AI PC understands plain questions only, not our payloads.
        if (peerId != config.aiPeerId) {
            contacts.setUserId(peerId, session.userId)
            outgoing.queueProfile(peerId)
        }
        outbox.flush(peerId, afterHandshake = true)
    }

    private fun List<MeshPeer>.inRange(): Set<PeerId> =
        filter { it.reachability != Reachability.UNKNOWN }.map { it.peerId }.toSet()

    private companion object {
        const val MAINTENANCE_MILLIS = 60_000L
    }
}
