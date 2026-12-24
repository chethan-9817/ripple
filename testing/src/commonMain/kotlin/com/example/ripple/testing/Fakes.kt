package com.example.ripple.testing

import com.example.ripple.shared.AiService
import com.example.ripple.shared.MeshService
import com.example.ripple.shared.Message
import com.example.ripple.shared.Peer
import com.example.ripple.shared.SecurityService

object Samples {
    val phone = Peer("phone", "Mira’s phone")
    val desktop = Peer("desktop", "Lab desktop")
    val peers = listOf(phone, desktop)
    val message = Message(phone.id, desktop.id, "Hello from Ripple")
}

class FakeMeshService(peers: List<Peer> = Samples.peers) : MeshService {
    private val available = peers.toList()
    private val inboxes = mutableMapOf<String, ArrayDeque<ByteArray>>()

    override fun discover() = available.toList()

    override fun connect(peerId: String): Boolean {
        if (available.none { it.id == peerId }) return false
        inboxes.getOrPut(peerId) { ArrayDeque() }
        return true
    }

    override fun disconnect(peerId: String) {
        inboxes.remove(peerId)
    }

    override fun send(peerId: String, payload: ByteArray): Boolean {
        val inbox = inboxes[peerId] ?: return false
        inbox.addLast(payload.copyOf())
        return true
    }

    fun receiveAt(peerId: String): ByteArray? = inboxes[peerId]?.removeFirstOrNull()
}

class FakeSecurityService(
    private val trustedIds: Set<String> = setOf(Samples.desktop.id)
) : SecurityService {
    override fun isTrusted(peerId: String) = peerId in trustedIds
}

class FakeAiService(
    private val respond: (String) -> String = { "Mock reply to “$it”" }
) : AiService {
    override suspend fun reply(prompt: String) = respond(prompt)
}
