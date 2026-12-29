package com.example.ripple.data

import com.example.ripple.model.Contact
import com.example.ripple.model.PeerId
import com.example.ripple.model.RequestState
import com.example.ripple.model.User
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class SqlProfileRepository(private val db: LocalDb) : ProfileRepository {
    override val user: Flow<User?> =
        db.oneOrNull(db.database.profileQueries.selectCurrent()).map { it?.toUser() }.distinctUntilChanged()

    override suspend fun current(): User? = db.transaction {
        profileQueries.selectCurrent().executeAsOneOrNull()?.toUser()
    }

    override suspend fun save(user: User) {
        db.transaction {
            profileQueries.saveRow(user.peerId.value, user.userId, user.displayName, user.certificateExpiresAt)
        }
    }

    override suspend fun setDisplayName(name: String) {
        db.transaction { profileQueries.setDisplayName(name) }
    }

    override suspend fun setCertificateExpiry(expiresAt: Long) {
        db.transaction { profileQueries.setCertificateExpiresAt(expiresAt) }
    }
}

class SqlContactRepository(private val db: LocalDb) : ContactRepository {
    override val known: Flow<List<Contact>> =
        db.list(db.database.contactQueries.selectAll()).map { rows -> rows.map { it.toContact() } }.distinctUntilChanged()

    override val contacts: Flow<List<Contact>> = known.map { all ->
        all.filter { it.requestState == RequestState.ACCEPTED }.sortedBy { it.displayName.lowercase() }
    }

    override val requests: Flow<List<Contact>> = known.map { all ->
        all.filter { it.requestState == RequestState.PENDING && !it.blocked }
    }

    override fun observe(peerId: PeerId): Flow<Contact?> =
        db.oneOrNull(db.database.contactQueries.byId(peerId.value)).map { it?.toContact() }.distinctUntilChanged()

    override suspend fun get(peerId: PeerId): Contact? = db.transaction { findContact(peerId) }

    override suspend fun add(peerId: PeerId, nickname: String?) {
        db.transaction {
            contactQueries.ensure(peerId.value)
            contactQueries.setRequestState(RequestState.ACCEPTED.name, peerId.value)
            if (!nickname.isNullOrBlank()) contactQueries.setNickname(nickname.trim(), peerId.value)
        }
    }

    override suspend fun rename(peerId: PeerId, nickname: String?) {
        db.transaction { contactQueries.setNickname(nickname?.trim()?.ifEmpty { null }, peerId.value) }
    }

    override suspend fun setBlocked(peerId: PeerId, blocked: Boolean) {
        db.transaction {
            contactQueries.ensure(peerId.value)
            contactQueries.setBlocked(blocked.toLong(), peerId.value)
        }
    }

    override suspend fun setVerified(peerId: PeerId, verified: Boolean) {
        db.transaction {
            contactQueries.setVerified(verified.toLong(), peerId.value)
            // Checking the QR code in person answers the warning.
            if (verified) contactQueries.setPreviousPeerId(null, peerId.value)
        }
    }

    override suspend fun setLastSeen(peerId: PeerId, lastSeen: Long) {
        db.transaction {
            contactQueries.ensure(peerId.value)
            contactQueries.setLastSeen(lastSeen, peerId.value)
        }
    }

    override suspend fun setUserId(peerId: PeerId, userId: String) {
        db.transaction {
            contactQueries.ensure(peerId.value)
            val before = findContact(peerId)
            if (before?.userId != userId) {
                contactQueries.setUserId(userId, peerId.value)
                val older = contactQueries.othersWithUser(userId, peerId.value).executeAsList()
                    .map { it.toContact() }
                    .firstOrNull { it.requestState == RequestState.ACCEPTED }
                contactQueries.setPreviousPeerId(older?.peerId?.value, peerId.value)
            }
        }
    }

    override suspend fun dismissKeyWarning(peerId: PeerId) {
        db.transaction { contactQueries.setPreviousPeerId(null, peerId.value) }
    }

    /** Keeps a bare record, because the person may still share a group with us. */
    override suspend fun delete(peerId: PeerId) {
        db.transaction {
            contactQueries.setRequestState(RequestState.NONE.name, peerId.value)
            contactQueries.setNickname(null, peerId.value)
            contactQueries.setVerified(0L, peerId.value)
            contactQueries.setBlocked(0L, peerId.value)
            contactQueries.setPreviousPeerId(null, peerId.value)
        }
    }
}
