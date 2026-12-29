package com.example.ripple.domain

import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.service.Envelope
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.MeshService
import com.example.ripple.service.SecureSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Runs handshakes, at most one per peer at a time. */
class SessionManager(
    private val identity: IdentityService,
    private val mesh: MeshService,
    private val clock: AppClock,
    private val ids: IdGenerator,
    private val scope: CoroutineScope,
) {
    /** Called each time a handshake finishes, no matter who started it. */
    var onSessionReady: suspend (SecureSession) -> Unit = {}

    private val lock = Any()
    private val running = mutableMapOf<PeerId, Job>()
    private val lastRepair = mutableMapOf<PeerId, Long>()

    fun isHandshaking(peerId: PeerId): Boolean = synchronized(lock) { running[peerId]?.isActive == true }

    fun start(me: PeerId, peerId: PeerId) {
        synchronized(lock) {
            if (running[peerId]?.isActive != true) {
                running[peerId] = scope.launch { tryHandshake(me, peerId) }
            }
        }
    }

    /** After an unreadable packet. Limited, so bad packets cannot cause endless handshakes. */
    fun repair(me: PeerId, peerId: PeerId) {
        val now = clock.now()
        val allowed = synchronized(lock) {
            val last = lastRepair[peerId]
            (last == null || now - last >= REPAIR_INTERVAL_MILLIS).also { if (it) lastRepair[peerId] = now }
        }
        if (allowed) start(me, peerId)
    }

    /** Throws [IdentityException] if the handshake message is not valid. */
    suspend fun onHandshake(me: PeerId, envelope: Envelope) {
        val peerId = envelope.sourceId
        val result = identity.processHandshake(peerId, envelope.payload)
        result.reply?.let { reply -> mesh.send(handshakeEnvelope(me, peerId, reply)) }
        result.session?.let { session ->
            synchronized(lock) { running.remove(peerId) }?.cancel()
            scope.launch { onSessionReady(session) }
        }
    }

    fun reset() {
        val jobs = synchronized(lock) {
            lastRepair.clear()
            running.values.toList().also { running.clear() }
        }
        jobs.forEach { it.cancel() }
    }

    private suspend fun tryHandshake(me: PeerId, peerId: PeerId) {
        repeat(MAX_ATTEMPTS) {
            val hello = try {
                identity.initiateHandshake(peerId)
            } catch (_: IdentityException) {
                return
            }
            mesh.send(handshakeEnvelope(me, peerId, hello))
            delay(REPLY_TIMEOUT_MILLIS)
            // Out of range: stop here. We try again when the peer comes back.
            val inRange = mesh.peers.value.any {
                it.peerId == peerId && it.reachability != Reachability.UNKNOWN
            }
            if (!inRange) return
        }
    }

    private fun handshakeEnvelope(me: PeerId, peerId: PeerId, payload: ByteArray) =
        Envelope(ids.newId(), me, peerId, EnvelopeKind.HANDSHAKE, payload)

    private companion object {
        const val REPLY_TIMEOUT_MILLIS = 15_000L
        const val REPAIR_INTERVAL_MILLIS = 60_000L
        const val MAX_ATTEMPTS = 3
    }
}
