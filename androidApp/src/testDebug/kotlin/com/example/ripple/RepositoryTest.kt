package com.example.ripple

import com.example.ripple.data.SqlContactRepository
import com.example.ripple.data.SqlConversationRepository
import com.example.ripple.data.SqlGroupRepository
import com.example.ripple.data.SqlLocalDataRepository
import com.example.ripple.data.SqlMessageRepository
import com.example.ripple.data.SqlProfileRepository
import com.example.ripple.data.saveGroup
import com.example.ripple.model.Group
import com.example.ripple.model.GroupState
import com.example.ripple.model.RequestState
import com.example.ripple.model.User
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class RepositoryTest {
    private val chat = "p:${ALICE.value}"

    @Test
    fun messagesAreOrderedBySortKeyThenSender() = runTest {
        val db = newTestDb()
        db.transaction {
            insertMessage("third", sender = BOB, sortKey = 2)
            insertMessage("second", sender = ALICE, sortKey = 2)
            insertMessage("first", sender = BOB, sortKey = 1)
        }
        val messages = SqlMessageRepository(db, SqlContactRepository(db)).observeLatest(chat, 10).first()
        assertEquals(listOf("first", "second", "third"), messages.map { it.id })
    }

    @Test
    fun aPageHoldsTheNewestMessages() = runTest {
        val db = newTestDb()
        db.transaction { (1..5).forEach { insertMessage("m$it", sortKey = it.toLong()) } }
        val page = SqlMessageRepository(db, SqlContactRepository(db)).observeLatest(chat, 2).first()
        assertEquals(listOf("m4", "m5"), page.map { it.id })
    }

    @Test
    fun searchTreatsWildcardsAsText() = runTest {
        val db = newTestDb()
        db.transaction {
            insertMessage("a", body = "100% sure")
            insertMessage("b", body = "100 people")
        }
        val messages = SqlMessageRepository(db, SqlContactRepository(db))
        assertEquals(listOf("a"), messages.search(chat, "100%").first().map { it.id })
        assertEquals(2, messages.search(chat, "100").first().size)
    }

    @Test
    fun messageIdIsUniquePerSenderOnly() = runTest {
        val db = newTestDb()
        db.transaction {
            insertMessage("same", sender = ALICE)
            insertMessage("same", sender = BOB)
        }
        assertFails { db.transaction { insertMessage("same", sender = BOB) } }
        assertEquals(2, SqlMessageRepository(db, SqlContactRepository(db)).observeLatest(chat, 10).first().size)
    }

    @Test
    fun contactLifecycle() = runTest {
        val contacts = SqlContactRepository(newTestDb())
        contacts.add(ALICE, "Ally")
        assertEquals("Ally", contacts.get(ALICE)?.displayName)
        contacts.rename(ALICE, " ")
        assertEquals(ALICE.shortId(), contacts.get(ALICE)?.displayName)
        contacts.setBlocked(ALICE, true)
        assertTrue(assertNotNull(contacts.get(ALICE)).blocked)
        contacts.delete(ALICE)
        assertTrue(contacts.contacts.first().isEmpty())
        assertEquals(RequestState.NONE, contacts.get(ALICE)?.requestState)
    }

    @Test
    fun knownUserWithNewPeerIdIsFlagged() = runTest {
        val contacts = SqlContactRepository(newTestDb())
        contacts.add(ALICE)
        contacts.setUserId(ALICE, "alice")
        contacts.setUserId(BOB, "alice")
        assertEquals(ALICE, contacts.get(BOB)?.previousPeerId)
        assertNull(contacts.get(ALICE)?.previousPeerId)
        contacts.dismissKeyWarning(BOB)
        contacts.setUserId(BOB, "alice")
        assertNull(contacts.get(BOB)?.previousPeerId)
    }

    @Test
    fun conversationShowsPreviewDraftAndUnread() = runTest {
        val db = newTestDb()
        val contacts = SqlContactRepository(db)
        val conversations = SqlConversationRepository(db, contacts, SqlGroupRepository(db))
        contacts.add(ALICE, "Alice")
        val id = conversations.openPersonal(ALICE)
        conversations.setDraft(id, "hel")
        db.transaction {
            insertMessage("old", sortKey = 1)
            insertMessage("new", sortKey = 2)
            conversationQueries.addUnread(id)
        }
        val conversation = assertNotNull(conversations.observe(id).first())
        assertEquals("Alice", conversation.title)
        assertEquals("new", conversation.lastMessage)
        assertEquals("hel", conversation.draft)
        assertEquals(1, conversation.unreadCount)
    }

    @Test
    fun groupKeepsMemberOrder() = runTest {
        val db = newTestDb()
        val group = Group("g1", "Team", BOB, 3, GroupState.ACTIVE, listOf(CAROL, ME, BOB))
        db.transaction { saveGroup(group) }
        assertEquals(group, SqlGroupRepository(db).get("g1"))
    }

    @Test
    fun wipeRemovesEverything() = runTest {
        val db = newTestDb()
        val contacts = SqlContactRepository(db)
        val profile = SqlProfileRepository(db)
        contacts.add(ALICE)
        profile.save(User(ME, "me", "Me", 5))
        db.transaction { insertMessage("m") }
        SqlLocalDataRepository(db).wipe()
        assertNull(profile.current())
        assertTrue(contacts.known.first().isEmpty())
        assertEquals(0L, db.transaction { messageQueries.maxSortKey("p:${ALICE.value}").executeAsOne() })
    }
}
