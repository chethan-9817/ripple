package com.example.ripple.domain

import com.example.ripple.AppConfig
import com.example.ripple.data.GroupStore
import com.example.ripple.data.IncomingResult
import com.example.ripple.data.IncomingStore
import com.example.ripple.data.OutgoingStore
import com.example.ripple.model.PeerId
import com.example.ripple.service.DeliveryDecision
import com.example.ripple.service.DeliverySink
import com.example.ripple.service.Envelope
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.IdentityException
import com.example.ripple.service.IdentityService
import com.example.ripple.service.PacketAad
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Takes every envelope from Mesh. Content is saved before Accepted is returned. */
class Receiver(
    private val incoming: IncomingStore,
    private val outgoing: OutgoingStore,
    private val groups: GroupStore,
    private val outbox: Outbox,
    private val sessions: SessionManager,
    private val identity: IdentityService,
    private val notifier: MessageNotifier,
    private val config: AppConfig,
) : DeliverySink {
    private val mutex = Mutex()

    override suspend fun onEnvelope(envelope: Envelope): DeliveryDecision {
        // One at a time, so two copies of an envelope cannot both look new.
        val result = mutex.withLock {
            val me = outgoing.me()
            when {
                me == null || envelope.destinationId != me -> IncomingResult.Refused
                incoming.isKnown(envelope.sourceId, envelope.messageId) -> return DeliveryDecision.AlreadyAccepted
                incoming.isBlocked(envelope.sourceId) -> IncomingResult.Refused
                envelope.kind == EnvelopeKind.HANDSHAKE -> handshake(me, envelope)
                else -> message(me, envelope)
            }
        }
        return when (result) {
            is IncomingResult.Accepted -> {
                outbox.requestFlush(result.notify)
                result.message?.let { notifier.onMessage(it) }
                DeliveryDecision.Accepted
            }
            IncomingResult.Refused -> DeliveryDecision.Rejected
        }
    }

    private suspend fun handshake(me: PeerId, envelope: Envelope): IncomingResult =
        try {
            sessions.onHandshake(me, envelope)
            incoming.record(envelope.sourceId, envelope.messageId)
            IncomingResult.Accepted()
        } catch (_: IdentityException) {
            IncomingResult.Refused
        }

    private suspend fun message(me: PeerId, envelope: Envelope): IncomingResult {
        val source = envelope.sourceId
        val plaintext = try {
            identity.decryptPacket(source, PacketAad.of(source, me), envelope.payload)
        } catch (_: IdentityException) {
            // Keep the current session. One bad packet does not prove it is broken.
            sessions.repair(me, source)
            return IncomingResult.Refused
        }
        if (source == config.aiPeerId) {
            return incoming.saveAiReply(source, envelope.messageId, plaintext.decodeToString())
        }
        return when (val payload = PayloadCodec.decode(plaintext)) {
            is Payload.Text -> incoming.saveText(source, envelope.messageId, payload)
            is Payload.Read -> incoming.saveRead(source, envelope.messageId, payload)
            is Payload.Profile -> incoming.saveProfile(source, envelope.messageId, payload)
            is Payload.GroupUpdate -> groups.applyUpdate(source, envelope.messageId, payload)
            is Payload.GroupLeave -> groups.applyLeave(source, envelope.messageId, payload)
            null -> IncomingResult.Refused
        }
    }
}
