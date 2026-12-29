package com.example.ripple.domain

import com.example.ripple.data.OutboxItem
import com.example.ripple.data.OutgoingStore
import com.example.ripple.data.ResendPlan
import com.example.ripple.model.PeerId
import com.example.ripple.service.Envelope
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.MeshService
import com.example.ripple.service.PacketAad
import com.example.ripple.service.SendResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Encrypts saved envelopes and gives them to Mesh, one at a time and in order. */
class Outbox(
    private val store: OutgoingStore,
    private val sessions: SessionManager,
    private val identity: IdentityService,
    private val mesh: MeshService,
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private var retry: Job? = null

    /** Sends in the background, so callers do not wait for encryption or Mesh. */
    fun requestFlush(peers: Collection<PeerId>) {
        if (peers.isNotEmpty()) scope.launch { peers.forEach { flush(it) } }
    }

    suspend fun flushAll() {
        store.waitingPeers().forEach { flush(it) }
    }

    /**
     * Sends what is waiting for [peerId]. Without a session this starts a handshake
     * and sends when it finishes. [afterHandshake] is that second and last try.
     */
    suspend fun flush(peerId: PeerId, afterHandshake: Boolean = false) {
        mutex.withLock {
            val me = store.me() ?: return
            if (sessions.isHandshaking(peerId)) return
            for (item in store.waiting(peerId)) {
                if (!submit(me, item, afterHandshake)) return
            }
        }
    }

    /** Sends again to every peer in [plan], after a new handshake where needed. */
    suspend fun resend(plan: ResendPlan) {
        val me = store.me() ?: return
        plan.needHandshake.forEach { sessions.start(me, it) }
        (plan.peers - plan.needHandshake).forEach { flush(it) }
    }

    /** Runs [block] while nothing is being submitted, so a deleted message cannot slip out. */
    suspend fun <T> whilePaused(block: suspend () -> T): T = mutex.withLock { block() }

    /** Returns false to stop sending to this peer for now. */
    private suspend fun submit(me: PeerId, item: OutboxItem, afterHandshake: Boolean): Boolean {
        val packet = try {
            identity.encryptPacket(item.peerId, PacketAad.of(me, item.peerId), item.payload.encodeToByteArray())
        } catch (_: IdentityException.NoSession) {
            if (afterHandshake) {
                store.markFailed(item.envelopeId)
                return true
            }
            sessions.start(me, item.peerId)
            return false
        } catch (_: IdentityException.Unavailable) {
            return false
        } catch (_: IdentityException) {
            store.markFailed(item.envelopeId)
            return true
        }
        val envelope = Envelope(item.envelopeId, me, item.peerId, EnvelopeKind.MESSAGE, packet)
        return when (mesh.send(envelope)) {
            SendResult.Queued -> {
                store.markHanded(item.envelopeId)
                true
            }
            SendResult.QueueFull -> {
                retryLater()
                false
            }
            SendResult.Unavailable -> false
        }
    }

    private fun retryLater() {
        if (retry?.isActive == true) return
        retry = scope.launch {
            delay(QUEUE_FULL_RETRY_MILLIS)
            retry = null
            flushAll()
        }
    }

    private companion object {
        const val QUEUE_FULL_RETRY_MILLIS = 30_000L
    }
}
