package com.example.ripple.domain

import com.example.ripple.model.PeerId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What travels inside an encrypted packet between two Ripple apps. */
sealed interface Payload {
    data class Text(
        val chatMessageId: String,
        val groupId: String?,
        val sortKey: Long,
        val body: String,
    ) : Payload

    data class Read(val chatMessageIds: List<String>) : Payload

    data class Profile(val displayName: String) : Payload

    /** Always carries the full member list, in order. */
    data class GroupUpdate(
        val groupId: String,
        val name: String,
        val adminId: PeerId,
        val members: List<PeerId>,
        val version: Long,
    ) : Payload

    data class GroupLeave(val groupId: String) : Payload
}

/** Encodes payloads as JSON with a version field. */
object PayloadCodec {
    private const val VERSION = 1
    private const val MAX_ID_LENGTH = 64
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    fun encode(payload: Payload): String {
        val wire = when (payload) {
            is Payload.Text -> Wire(
                VERSION, WireType.TEXT,
                chatMessageId = payload.chatMessageId,
                groupId = payload.groupId,
                sortKey = payload.sortKey,
                body = payload.body,
            )
            is Payload.Read -> Wire(VERSION, WireType.READ, chatMessageIds = payload.chatMessageIds)
            is Payload.Profile -> Wire(VERSION, WireType.PROFILE, displayName = payload.displayName)
            is Payload.GroupUpdate -> Wire(
                VERSION, WireType.GROUP_UPDATE,
                groupId = payload.groupId,
                name = payload.name,
                adminId = payload.adminId.value,
                members = payload.members.map { it.value },
                version = payload.version,
            )
            is Payload.GroupLeave -> Wire(VERSION, WireType.GROUP_LEAVE, groupId = payload.groupId)
        }
        return json.encodeToString(Wire.serializer(), wire)
    }

    /** Returns null for anything damaged, incomplete or from a newer version. */
    fun decode(bytes: ByteArray): Payload? {
        val wire = try {
            json.decodeFromString(Wire.serializer(), bytes.decodeToString())
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (wire.v != VERSION) return null
        return when (wire.type) {
            WireType.TEXT -> Payload.Text(
                chatMessageId = validId(wire.chatMessageId) ?: return null,
                groupId = wire.groupId?.let { validId(it) ?: return null },
                sortKey = wire.sortKey?.takeIf { it > 0 } ?: return null,
                body = wire.body ?: return null,
            )
            WireType.READ -> Payload.Read(wire.chatMessageIds ?: return null)
            WireType.PROFILE -> Payload.Profile(wire.displayName ?: return null)
            WireType.GROUP_UPDATE -> Payload.GroupUpdate(
                groupId = validId(wire.groupId) ?: return null,
                name = wire.name ?: return null,
                adminId = PeerId.parseOrNull(wire.adminId.orEmpty()) ?: return null,
                members = wire.members?.map { PeerId.parseOrNull(it) ?: return null } ?: return null,
                version = wire.version ?: return null,
            )
            WireType.GROUP_LEAVE -> Payload.GroupLeave(validId(wire.groupId) ?: return null)
        }
    }

    private fun validId(id: String?): String? = id?.takeIf { it.isNotBlank() && it.length <= MAX_ID_LENGTH }

    @Serializable
    private enum class WireType {
        @SerialName("TEXT") TEXT,
        @SerialName("READ") READ,
        @SerialName("PROFILE") PROFILE,
        @SerialName("GROUP_UPDATE") GROUP_UPDATE,
        @SerialName("GROUP_LEAVE") GROUP_LEAVE,
    }

    @Serializable
    private data class Wire(
        val v: Int,
        val type: WireType,
        val chatMessageId: String? = null,
        val groupId: String? = null,
        val sortKey: Long? = null,
        val body: String? = null,
        val chatMessageIds: List<String>? = null,
        val displayName: String? = null,
        val name: String? = null,
        val adminId: String? = null,
        val members: List<String>? = null,
        val version: Long? = null,
    )
}
