package com.example.ripple.data

import com.example.ripple.model.Conversation
import com.example.ripple.model.ConversationType
import com.example.ripple.model.Delivery
import com.example.ripple.model.Group
import com.example.ripple.model.Message
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class SqlConversationRepository(
    private val db: LocalDb,
    contacts: ContactRepository,
    groups: GroupRepository,
) : ConversationRepository {
    override val conversations: Flow<List<Conversation>> = combine(
        db.list(db.database.conversationQueries.selectAll()),
        db.list(db.database.messageQueries.newestPerConversation()),
        contacts.known,
        groups.groups,
    ) { rows, newest, people, allGroups ->
        val newestById = newest.associateBy { it.conversationId }
        val names = people.associate { it.peerId.value to it.displayName }
        val groupNames = allGroups.associate { it.id to it.name }
        rows.map { row ->
            val type = ConversationType.valueOf(row.type)
            val last = newestById[row.id]
            Conversation(
                id = row.id,
                type = type,
                targetId = row.targetId,
                title = when (type) {
                    ConversationType.PERSONAL -> names[row.targetId] ?: row.targetId.take(8)
                    ConversationType.GROUP -> groupNames[row.targetId].orEmpty()
                    ConversationType.AI -> "AI"
                },
                unreadCount = row.unreadCount.toInt(),
                draft = row.draft,
                lastMessage = last?.body,
                lastMessageAt = last?.createdAt,
                lastStatus = last?.let { MessageStatus.valueOf(it.status) },
                lastOutgoing = last?.outgoing == 1L,
            )
        }.sortedByDescending { it.lastMessageAt ?: 0L }
    }.distinctUntilChanged()

    override fun observe(id: String): Flow<Conversation?> =
        conversations.map { all -> all.firstOrNull { it.id == id } }.distinctUntilChanged()

    override suspend fun openPersonal(peerId: PeerId): String = db.transaction {
        contactQueries.ensure(peerId.value)
        ensurePersonalConversation(peerId)
    }

    override suspend fun openAi(peerId: PeerId): String = db.transaction { ensureAiConversation(peerId) }

    override suspend fun setDraft(id: String, draft: String) {
        db.transaction { conversationQueries.setDraft(draft, id) }
    }
}

class SqlMessageRepository(
    private val db: LocalDb,
    contacts: ContactRepository,
) : MessageRepository {
    private val names: Flow<Map<String, String>> =
        contacts.known.map { all -> all.associate { it.peerId.value to it.displayName } }.distinctUntilChanged()

    override fun observeLatest(conversationId: String, limit: Int): Flow<List<Message>> =
        combine(db.list(db.database.messageQueries.latest(conversationId, limit.toLong())), names) { rows, names ->
            rows.asReversed().map { it.toMessage(names.nameOf(it.senderId)) }
        }

    override fun search(conversationId: String, text: String): Flow<List<Message>> {
        val escaped = text.replace("!", "!!").replace("%", "!%").replace("_", "!_")
        val rows = db.list(db.database.messageQueries.searchText(conversationId, "%$escaped%"))
        return combine(rows, names) { found, names ->
            found.map { it.toMessage(names.nameOf(it.senderId)) }
        }
    }

    override fun observe(senderId: PeerId, messageId: String): Flow<Message?> =
        combine(db.oneOrNull(db.database.messageQueries.byKey(senderId.value, messageId)), names) { row, names ->
            row?.takeIf { it.deleted == 0L }?.let { it.toMessage(names.nameOf(it.senderId)) }
        }

    override fun observeDeliveries(messageId: String): Flow<List<Delivery>> =
        combine(db.list(db.database.deliveryQueries.forMessage(messageId)), names) { rows, names ->
            rows.map { row ->
                Delivery(
                    peerId = PeerId(row.peerId),
                    name = names.nameOf(row.peerId),
                    status = MessageStatus.valueOf(row.status),
                    sentAt = row.sentAt,
                    deliveredAt = row.deliveredAt,
                    readAt = row.readAt,
                )
            }
        }

    private fun Map<String, String>.nameOf(peerId: String): String = this[peerId] ?: peerId.take(8)
}

class SqlGroupRepository(private val db: LocalDb) : GroupRepository {
    override val groups: Flow<List<Group>> = combine(
        db.list(db.database.groupsQueries.selectAll()),
        db.list(db.database.groupsQueries.allMembers()),
    ) { rows, members ->
        val byGroup = members.groupBy({ it.groupId }, { PeerId(it.peerId) })
        rows.map { it.toGroup(byGroup[it.id].orEmpty()) }
    }.distinctUntilChanged()

    override fun observe(id: String): Flow<Group?> =
        groups.map { all -> all.firstOrNull { it.id == id } }.distinctUntilChanged()

    override suspend fun get(id: String): Group? = db.transaction { findGroup(id) }
}

class SqlLocalDataRepository(private val db: LocalDb) : LocalDataRepository {
    override suspend fun wipe() {
        db.transaction {
            deliveryQueries.deleteAll()
            messageQueries.deleteAll()
            conversationQueries.deleteAll()
            groupsQueries.deleteAllMembers()
            groupsQueries.deleteAllGroups()
            receivedEnvelopeQueries.deleteAll()
            contactQueries.deleteAll()
            profileQueries.deleteAll()
        }
    }
}
