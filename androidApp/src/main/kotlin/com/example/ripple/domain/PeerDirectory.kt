package com.example.ripple.domain

import com.example.ripple.AppConfig
import com.example.ripple.data.ContactRepository
import com.example.ripple.model.Contact
import com.example.ripple.model.Peer
import com.example.ripple.model.PeerId
import com.example.ripple.model.Reachability
import com.example.ripple.model.RequestState
import com.example.ripple.service.MeshPeer
import com.example.ripple.service.MeshService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Joins what Mesh sees with what we know about each person. */
class PeerDirectory(
    private val mesh: MeshService,
    private val contacts: ContactRepository,
    private val config: AppConfig,
) {
    /** Closest first. The AI PC has its own screen, so it is left out. */
    val nearby: Flow<List<Peer>> = combine(mesh.peers, contacts.known) { peers, known ->
        val byId = known.associateBy { it.peerId }
        peers.filter { it.peerId != config.aiPeerId }
            .map { toPeer(it.peerId, it, byId[it.peerId]) }
            .sortedWith(compareBy({ it.reachability.ordinal }, { it.hops ?: 0 }, { it.name.lowercase() }))
    }.distinctUntilChanged()

    val aiReachable: Flow<Boolean> = mesh.peers.map { peers ->
        peers.any { it.peerId == config.aiPeerId && it.reachability != Reachability.UNKNOWN }
    }.distinctUntilChanged()

    /** One person, in range or not. */
    fun observe(peerId: PeerId): Flow<Peer> = combine(mesh.peers, contacts.observe(peerId)) { peers, contact ->
        toPeer(peerId, peers.firstOrNull { it.peerId == peerId }, contact)
    }.distinctUntilChanged()

    fun isInRange(peerId: PeerId): Boolean =
        mesh.peers.value.any { it.peerId == peerId && it.reachability != Reachability.UNKNOWN }

    suspend fun refresh() = mesh.discover()

    private fun toPeer(peerId: PeerId, seen: MeshPeer?, contact: Contact?) = Peer(
        peerId = peerId,
        name = contact?.displayName ?: peerId.shortId(),
        reachability = seen?.reachability ?: Reachability.UNKNOWN,
        hops = seen?.hops?.takeIf { seen.reachability == Reachability.MULTI_HOP },
        lastSeen = listOfNotNull(seen?.lastSeen, contact?.lastSeen).maxOrNull(),
        isContact = contact?.requestState == RequestState.ACCEPTED,
        verified = contact?.verified == true,
        blocked = contact?.blocked == true,
    )
}
