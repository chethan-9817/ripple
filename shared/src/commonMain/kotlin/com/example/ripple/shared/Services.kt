package com.example.ripple.shared

data class Peer(val id: String, val name: String)
data class Message(val senderId: String, val recipientId: String, val text: String)

interface MeshService {
    fun discover(): List<Peer>
    fun connect(peerId: String): Boolean
    fun disconnect(peerId: String)

    /** True when accepted for sending. Delivery may still be pending. */
    fun send(peerId: String, payload: ByteArray): Boolean
}

interface SecurityService {
    /** Checks the local trust record for a peer. */
    fun isTrusted(peerId: String): Boolean
}

interface AiService {
    suspend fun reply(prompt: String): String
}
