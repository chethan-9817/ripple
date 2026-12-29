@file:OptIn(ExperimentalCoroutinesApi::class)

package com.example.ripple

import com.example.ripple.data.GroupStore
import com.example.ripple.data.IncomingStore
import com.example.ripple.data.OutgoingStore
import com.example.ripple.data.Settings
import com.example.ripple.data.SettingsRepository
import com.example.ripple.data.SqlContactRepository
import com.example.ripple.data.SqlConversationRepository
import com.example.ripple.data.SqlGroupRepository
import com.example.ripple.data.SqlMessageRepository
import com.example.ripple.data.SqlProfileRepository
import com.example.ripple.data.ThemeMode
import com.example.ripple.domain.AppClock
import com.example.ripple.domain.AppVisibility
import com.example.ripple.domain.ChatActions
import com.example.ripple.domain.ContactActions
import com.example.ripple.domain.Enrollment
import com.example.ripple.domain.GroupActions
import com.example.ripple.domain.IdGenerator
import com.example.ripple.domain.IncomingMessage
import com.example.ripple.domain.MeshController
import com.example.ripple.domain.MessagingEngine
import com.example.ripple.domain.Outbox
import com.example.ripple.domain.Payload
import com.example.ripple.domain.PayloadCodec
import com.example.ripple.domain.PeerDirectory
import com.example.ripple.domain.PermissionMonitor
import com.example.ripple.domain.Receiver
import com.example.ripple.domain.SessionManager
import com.example.ripple.fake.FakeBackendService
import com.example.ripple.fake.FakeCrypto
import com.example.ripple.fake.FakeIdentityService
import com.example.ripple.fake.FakeMeshService
import com.example.ripple.model.Message
import com.example.ripple.model.MessageStatus
import com.example.ripple.model.PeerId
import com.example.ripple.model.PermissionItem
import com.example.ripple.model.User
import com.example.ripple.service.DeliveryDecision
import com.example.ripple.service.Envelope
import com.example.ripple.service.EnvelopeKind
import com.example.ripple.service.PacketAad
import com.example.ripple.service.SendState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent

val AI_PC = PeerId("a1000000000000000000000000000009")
const val HOUR = 60L * 60 * 1000

class MemorySettings : SettingsRepository {
    override val settings = MutableStateFlow(Settings())
    override suspend fun setTheme(theme: ThemeMode) = settings.update { it.copy(theme = theme) }
    override suspend fun setReadReceipts(enabled: Boolean) = settings.update { it.copy(readReceipts = enabled) }
    override suspend fun setHideNotificationText(hidden: Boolean) =
        settings.update { it.copy(hideNotificationText = hidden) }
    override suspend fun setPermissionsAsked() = settings.update { it.copy(permissionsAsked = true) }
    override suspend fun clear() {
        settings.value = Settings()
    }
}

/** The real logic and database, with fake services and virtual time. */
class TestApp(private val scope: TestScope) {
    /** Move this to jump ahead without running timers. */
    var skew = 0L
    val clock = AppClock { 1_000_000_000L + scope.testScheduler.currentTime + skew }
    private var nextId = 0
    val ids = IdGenerator { "id-${++nextId}" }
    val config = AppConfig(aiPeerId = AI_PC)

    val db = scope.newTestDb()
    val profile = SqlProfileRepository(db)
    val contacts = SqlContactRepository(db)
    val groups = SqlGroupRepository(db)
    val conversations = SqlConversationRepository(db, contacts, groups)
    val messages = SqlMessageRepository(db, contacts)
    val settings = MemorySettings()

    val mesh = FakeMeshService(scope.backgroundScope)
    val identity = FakeIdentityService(ME, "me")
    val notified = mutableListOf<IncomingMessage>()

    val outgoing = OutgoingStore(db, clock, ids)
    val incoming = IncomingStore(db, clock)
    val groupStore = GroupStore(db, clock, ids)
    val sessions = SessionManager(identity, mesh, clock, ids, scope.backgroundScope)
    val outbox = Outbox(outgoing, sessions, identity, mesh, scope.backgroundScope)
    val receiver = Receiver(
        incoming, outgoing, groupStore, outbox, sessions, identity, { notified += it }, config,
    )
    val groupActions = GroupActions(groupStore, outbox)
    val engine = MessagingEngine(
        mesh, receiver, sessions, outbox, outgoing, contacts, clock, config, scope.backgroundScope,
    )
    val chat = ChatActions(outgoing, outbox, mesh, settings)

    val backend = FakeBackendService(clock::now)
    val enrollment = Enrollment(identity, backend, profile, clock)
    var permissionItems = emptyList<PermissionItem>()
    val permissions = PermissionMonitor { permissionItems }
    val visibility = AppVisibility()
    val meshController = MeshController(mesh, outbox, permissions, profile, visibility, scope.backgroundScope)
    val directory = PeerDirectory(mesh, contacts, config)
    val contactActions = ContactActions(contacts, profile, outgoing, outbox, sessions, directory, chat)

    suspend fun start() {
        profile.save(User(ME, "me", "Me", Long.MAX_VALUE))
        engine.start()
        settle()
    }

    fun settle() = scope.runCurrent()

    /** Opens a chat with an accepted contact who has a session. */
    suspend fun chatWith(peerId: PeerId): String {
        contacts.add(peerId)
        identity.openSession(peerId)
        return conversations.openPersonal(peerId)
    }

    suspend fun messagesIn(conversationId: String): List<Message> =
        messages.observeLatest(conversationId, 100).first()

    suspend fun onlyMessage(conversationId: String): Message = messagesIn(conversationId).single()

    suspend fun statusOf(conversationId: String): MessageStatus = onlyMessage(conversationId).status

    suspend fun report(messageId: String, state: SendState) {
        mesh.report(messageId, state)
        settle()
    }

    /** Payloads we sent to [peerId], decoded. */
    fun sentTo(peerId: PeerId): List<Payload> = sentMessages(peerId).mapNotNull {
        PayloadCodec.decode(FakeCrypto.open(PacketAad.of(ME, peerId), it.payload))
    }

    fun sentMessages(peerId: PeerId): List<Envelope> =
        mesh.sent.filter { it.destinationId == peerId && it.kind == EnvelopeKind.MESSAGE }

    fun sentHandshakes(peerId: PeerId): List<Envelope> =
        mesh.sent.filter { it.destinationId == peerId && it.kind == EnvelopeKind.HANDSHAKE }

    suspend fun receive(from: PeerId, payload: Payload, envelopeId: String): DeliveryDecision =
        receiveText(from, PayloadCodec.encode(payload), envelopeId)

    suspend fun receiveText(from: PeerId, plaintext: String, envelopeId: String): DeliveryDecision {
        identity.openSession(from)
        val packet = FakeCrypto.seal(PacketAad.of(from, ME), plaintext.encodeToByteArray())
        return receiveRaw(from, packet, envelopeId, EnvelopeKind.MESSAGE)
    }

    suspend fun receiveRaw(from: PeerId, bytes: ByteArray, envelopeId: String, kind: EnvelopeKind): DeliveryDecision {
        val decision = mesh.receive(Envelope(envelopeId, from, ME, kind, bytes))
        settle()
        return decision
    }

    /** The peer answers our handshake. */
    suspend fun answerHandshake(from: PeerId, userId: String = "user-${from.shortId()}") {
        receiveRaw(from, FakeCrypto.welcome(userId), "welcome-${++nextId}", EnvelopeKind.HANDSHAKE)
    }
}
