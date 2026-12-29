# Ripple Android: Data and App Logic tasks (Person 3 + Person 4)

## Read first
1. Root `AGENTS.md`: repo rules.
2. `androidApp/AGENTS.md`: the feature spec. Where this file differs from it, this file wins.
3. `mesh/AGENTS.md` and `security/AGENTS.md`: context only.

## Rules
- Change only `androidApp/`. The one exception is adding libraries to `gradle/libs.versions.toml`.
- Do not edit `shared/`, `mesh/`, `security/`, `desktopApp/`, `testing/` or `playground/`.
- `shared/.../Services.kt` does not match our spec. Do not use it. Define our own interfaces (Phase 1).
- `androidApp` is a plain Android module. Code goes in `src/main/kotlin/com/example/ripple/`.
- Fakes go in `src/debug`, never in `src/main`. Release wiring must still compile, with services reported as unavailable.
- Screens, theme and navigation belong to teammates. Give them ViewModels, not finished UI. A plain debug screen is fine for checking.
- Check that each library version supports the Kotlin and AGP versions in the catalog. Do not guess versions.
- Do one phase at a time. At the end run `./gradlew :androidApp:assembleDebug :androidApp:testDebugUnitTest`, report the results, and stop for review.

## Suggested packages
| Package | Contents |
|---|---|
| `model` | User, Contact, Peer, Conversation, Message, Group, MessageStatus |
| `service` | Interfaces for Mesh, Identity, backend |
| `data` | SQLDelight database, repositories, preferences |
| `domain` | Use cases: send, receive, resend, groups, enrollment |
| `ui/<feature>` | ViewModel and UiState for each screen |
| `di` | Koin modules |

---

## Phase 1: Setup and contracts
- [ ] Add Koin, coroutines, serialization, SQLDelight, SQLCipher, DataStore, lifecycle ViewModel and test libraries.
- [ ] Add an `Application` class and start Koin in it.
- [ ] Set `android:allowBackup="false"`. A restored encrypted database cannot open without its Keystore key.
- [ ] Write the models and the seven statuses: PENDING, SENT, DELIVERED, READ, UNCONFIRMED, EXPIRED, FAILED.
- [ ] Write the service interfaces from the spec's Integration Contract, plus:
  - Mesh radio state: Ready, Unsupported, RadioOff, PermissionRequired
  - Mesh send state `CANCELLED` and send error `QueueFull`
  - Identity: delete stored identity
  - `encryptPacket` and `decryptPacket` take `aad` = sender PeerID + receiver PeerID + protocol version
- [ ] Write repository interfaces and a UiState + actions for every screen in the spec's navigation, plus message requests, group creation and QR scanner.
- [ ] Write basic fakes with controllable peers, delivery states, failures and incoming messages.

**Share the UiState classes with Person 2 as soon as this phase is done.**

## Phase 2: Database
- [ ] SQLDelight schema from F7, encrypted with SQLCipher. Protect the key with Android Keystore.
- [ ] Add to the F7 schema:
  - table `received_envelope` (sourceId, messageId, receivedAt), unique on the pair
  - `delivery.handedToMesh`, so a restart knows what was already submitted
  - a request state on `contact` (pending or accepted)
- [ ] Treat `chatMessageId` as unique per sender, not globally.
- [ ] Repositories: contacts, conversations, messages (paged, with search), groups, profile.
- [ ] Contact add, rename, block, delete. Drafts, unread count, delete conversation, wipe local data.
- [ ] Migrations and tests for queries, ordering and migrations.

## Phase 3: Send, receive and resend
- [ ] Payload encoding for TEXT, READ, PROFILE, GROUP_UPDATE, GROUP_LEAVE, with a version field.
- [ ] Send flow from the spec. If `encryptPacket` fails because there is no usable session, redo the handshake and retry once before marking FAILED.
- [ ] On `QueueFull`, keep the message PENDING and try again later.
- [ ] Receive flow from the spec, with these changes:
  - Check `(sourceId, messageId)` in `received_envelope` before decrypting. If present, return `AlreadyAccepted`.
  - Record every accepted envelope there, including READ, PROFILE and group payloads, in the same transaction as its data.
  - If decryption fails for a non-blocked peer, return `Rejected` and start a new handshake, rate limited. Do not clear the existing session because of one bad packet.
- [ ] Resend when a peer reappears within 24 hours:
  - EXPIRED and UNCONFIRMED: new `messageId`, same `chatMessageId`. Redo the handshake first for UNCONFIRMED, since the peer may have restarted and lost its session.
  - PENDING because the handshake never finished: retry the handshake.
  - After 24 hours, mark unsent messages EXPIRED and offer manual retry.
- [ ] A status never moves backwards, except when a resend or retry resets EXPIRED, UNCONFIRMED or FAILED to PENDING.
- [ ] Accept READ only from the recipient of that message.
- [ ] Tests: duplicates, ordering, late updates, lost session, restart with pending messages, resend, cancel.

## Phase 4: Groups
- [ ] Create, rename, add, remove, leave. One envelope per member.
- [ ] Accept GROUP_UPDATE only from the current admin, with a higher version. For an unknown group, the sender must be its `adminId` and we must be in the member list.
- [ ] Accept GROUP_LEAVE only for the sender themselves.
- [ ] Accept group TEXT only from a current member.
- [ ] Send the update to a removed member too, so their app knows.
- [ ] An admin who leaves first publishes an update naming the next member as admin.
- [ ] Show DELIVERED only when every member has received the message.

## Phase 5: Login, permissions and nearby
- [ ] Google sign-in with Credential Manager, then enrollment through the backend interface. Use a fake sign-in in debug, as no backend or client ID exists yet.
- [ ] Certificate renewal and expiry handling.
- [ ] Permission state, radio banner state, and `mesh.start()` after permissions are granted.
- [ ] Nearby list, reachability and `lastSeen`.
- [ ] PROFILE exchange, message requests, QR verification logic, and the warning when a known user has a new PeerID. Person 2 builds the camera screen.

## Phase 6: Notifications, AI and settings
- [ ] Register `DeliverySink` in `Application.onCreate`. Notify, open the correct chat, skip the chat on screen, allow hidden text.
- [ ] AI chat with `/web `, `/reset` and `/status`. The AI PC's PeerID is not decided, so keep it in one config value.
  - Replies are plain text: use the envelope `messageId` as `chatMessageId`, and the next local `sortKey`.
  - Never auto-resend an UNCONFIRMED question, because it could be answered twice. Offer manual retry.
- [ ] Theme, read receipts and notification privacy in DataStore. Wipe all data as in F10.

## Done when
- Every screen action works end to end with fakes.
- All tests pass and the debug build succeeds.
- Nothing outside `androidApp/` and the version catalog has changed.

## Left for later (needs other teams)
Real Mesh and Identity adapters, the real backend, and the AI PC connection.
