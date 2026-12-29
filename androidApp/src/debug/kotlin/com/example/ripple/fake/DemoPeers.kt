package com.example.ripple.fake

import com.example.ripple.domain.IdGenerator
import com.example.ripple.domain.Payload
import com.example.ripple.domain.PayloadCodec
import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.service.Envelope
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.PacketAad
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Simulated people and an AI PC who answer, so the debug app can be used alone. */
class DemoPeers(
    private val mesh: FakeMeshService,
    private val ids: IdGenerator,
    private val scope: CoroutineScope,
) {
    fun start() {
        mesh.onDelivered = ::respond
        mesh.onStarted = {
            mesh.showPeer(ALICE)
            mesh.showPeer(BOB, Reachability.MULTI_HOP, hops = 2)
            mesh.showPeer(DAVE, Reachability.UNKNOWN)
            mesh.showPeer(AI_PC)
            scope.launch { strangerSaysHello() }
        }
    }

    private suspend fun strangerSaysHello() {
        delay(5_000)
        mesh.showPeer(CAROL)
        val me = FakeIdentityService.DEFAULT_PEER_ID
        handshake(CAROL, me, FakeCrypto.hello(userId(CAROL)))
        // The same message ID every time, so a restart does not repeat it.
        send(CAROL, me, Payload.Profile(NAMES.getValue(CAROL)))
        send(CAROL, me, Payload.Text("demo-hello", null, 1, "Hi! We have not met yet."))
    }

    private suspend fun respond(envelope: Envelope) {
        val peer = envelope.destinationId
        val me = envelope.sourceId
        if (envelope.kind == EnvelopeKind.HANDSHAKE) {
            if (FakeCrypto.isHello(envelope.payload)) {
                handshake(peer, me, FakeCrypto.welcome(userId(peer)))
                NAMES[peer]?.let { send(peer, me, Payload.Profile(it)) }
            }
            return
        }
        val plaintext = FakeCrypto.open(PacketAad.of(me, peer), envelope.payload)
        if (peer == AI_PC) {
            delay(REPLY_DELAY_MILLIS)
            seal(peer, me, answer(plaintext.decodeToString()))
            return
        }
        val text = PayloadCodec.decode(plaintext) as? Payload.Text ?: return
        delay(REPLY_DELAY_MILLIS)
        send(peer, me, Payload.Read(listOf(text.chatMessageId)))
        delay(REPLY_DELAY_MILLIS)
        send(peer, me, Payload.Text(ids.newId(), text.groupId, text.sortKey + 1, "You said: ${text.body.take(200)}"))
    }

    private fun answer(question: String): String = when {
        question == "/reset" -> "> /reset\nContext cleared."
        question == "/status" -> "> /status\nReady. Nothing in the queue."
        question.startsWith("/web ") -> "> ${question.removePrefix("/web ")}\nThis is a simulated web answer."
        else -> "> $question\nThis is a simulated answer."
    }

    private suspend fun handshake(from: PeerId, to: PeerId, payload: ByteArray) {
        mesh.receive(Envelope(ids.newId(), from, to, EnvelopeKind.HANDSHAKE, payload))
    }

    private suspend fun send(from: PeerId, to: PeerId, payload: Payload) =
        seal(from, to, PayloadCodec.encode(payload))

    private suspend fun seal(from: PeerId, to: PeerId, plaintext: String) {
        val packet = FakeCrypto.seal(PacketAad.of(from, to), plaintext.encodeToByteArray())
        mesh.receive(Envelope(ids.newId(), from, to, EnvelopeKind.MESSAGE, packet))
    }

    private fun userId(peerId: PeerId) = "demo-${peerId.shortId()}"

    companion object {
        private const val REPLY_DELAY_MILLIS = 1_000L
        val ALICE = PeerId("a11ce000000000000000000000000001")
        val BOB = PeerId("b0b00000000000000000000000000002")
        val CAROL = PeerId("ca401000000000000000000000000003")
        val DAVE = PeerId("da5e0000000000000000000000000004")
        val AI_PC = PeerId("a1000000000000000000000000000009")
        private val NAMES = mapOf(ALICE to "Alice", BOB to "Bob", CAROL to "Carol", DAVE to "Dave")
    }
}
