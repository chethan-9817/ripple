# FEATURE.md: App UI and Logic

## Scope
Login, screens, app logic, local storage and notifications. Text only in v1. Android first.

## Stack
| Concern | Choice |
|---|---|
| Language and UI | Kotlin Multiplatform, Compose Multiplatform, Material 3 |
| Architecture | MVVM: Screen → ViewModel → UseCase → Repository |
| Async | Coroutines, Flow |
| Database | SQLDelight with SQLCipher |
| Preferences | DataStore |
| DI and navigation | Koin, Compose Navigation |

## Integration Contract

**Mesh:** `start()`, `stop()`, `discover()`, `send(envelope)`, `cancel(messageId)`, `peers`, `deliveryStates`, `DeliverySink` (returns `Accepted`, `AlreadyAccepted` or `Rejected`)

**Identity (`RippleCrypto`):** `getPublicKeys()`, `createEnrollmentProof()`, `enrollIdentity()`, `initiateHandshake()`, `processHandshake()`, `encryptPacket()`, `decryptPacket()`, `clearSession()`

**Envelope:** `messageId`, `sourceId`, `destinationId`, `kind` (handshake or message), `payload`. IDs for people are 16-byte `PeerID`s.

**Encrypted payload:**

| Type | Fields |
|---|---|
| `TEXT` | chatMessageId, groupId (optional), sortKey, body |
| `READ` | chatMessageIds |
| `PROFILE` | displayName |
| `GROUP_UPDATE` | groupId, name, adminId, members, version |
| `GROUP_LEAVE` | groupId |

The AI PC receives and returns plain UTF-8 text inside the encrypted packet.

All modules are built and tested against fake Mesh, Identity and backend implementations.

## Navigation
```
Sign in → Name → Permissions → Home
Home tabs: Chats | Nearby | Groups | AI | Profile
Chats   → Chat → Message info
Nearby  → Peer details → Chat / Verify (QR)
Groups  → Group chat → Group info
Profile → My QR / Contacts / Settings
```

## Core Flows

**Send**
1. Save the message as `PENDING`.
2. If there is no secure session, call `initiateHandshake`, send the result through Mesh and wait for `SessionReady`.
3. Call `encryptPacket`. On error, mark `FAILED`.
4. Call `send(envelope)`.
5. Update the status from `deliveryStates`, matched on `messageId`.

**Receive**
1. `DeliverySink` receives an envelope.
2. Handshake: pass it to `processHandshake` and send any reply.
3. If this `messageId` is already saved, return `AlreadyAccepted`.
4. Call `decryptPacket`. Return `Rejected` on failure or if the sender is blocked.
5. Save (skipping a repeated `chatMessageId`), then return `Accepted`.
6. Update the unread count and notify.

---

## Features

### F1. Login and Onboarding
**Deliverables**
- Google sign-in, display name and permission screens
- Identity certificate enrollment and renewal
- Banner when a radio is off, unsupported or missing a permission

**Implementation**
- Sign in with Android Credential Manager.
- Send the ID token to the Ripple backend and receive a challenge.
- Answer it with `createEnrollmentProof`, then store the returned certificate with `enrollIdentity`.
- The certificate lasts 30 days. Renew silently when online within 7 days of expiry, and ask the user to go online if it has expired.
- Request Bluetooth, nearby Wi-Fi and notification permissions (location on older Android), with a reason for each.
- Call `mesh.start()` once permissions are granted.

### F2. Design System
**Deliverables**
- Material 3 theme in light and dark
- Shared components: `Avatar`, `PeerRow`, `ConversationRow`, `MessageBubble`, `StatusIcon`, `ReachabilityBadge`, `Banner`, `EmptyState`

**Implementation**
- Keep colour, type and spacing tokens in one theme file.
- Pair every status colour with an icon or label.
- Keep animation minimal.

### F3. Profile and Contacts
**Deliverables**
- Edit name, show own QR code
- Contact list with rename, block, delete and QR verification

**Implementation**
- QR code holds the `PeerID` from `getPublicKeys()`.
- Scan with CameraX and bundled ML Kit; a matching `PeerID` marks the contact verified.
- Warn if a known user appears with a new `PeerID`.
- Exchange names with `PROFILE` once a session is ready; until then show a short ID.
- Generate avatar colour and initials from the `PeerID`.
- Messages from unknown senders appear as requests with Accept and Block.

### F4. Nearby Peers and Reachability
**Deliverables**
- Live peer list with reachability
- Start a chat or add a contact from a peer
- Header showing AI PC reachable, Mesh or No one in range

**Implementation**
- Collect `mesh.peers`; call `discover()` on opening the screen and on pull-to-refresh.

| Mesh state | Display |
|---|---|
| `DIRECT` | Filled dot, "Nearby" |
| `MULTI_HOP` | Hollow dot, "2, 3 or 4 hops away" (maximum 4) |
| `UNKNOWN` | Grey, "Last seen 10 min ago" |

- Save `lastSeen` locally.

### F5. Personal Messaging and Delivery Status
**Deliverables**
- Conversation list with preview, time and unread count
- Chat screen with send, delete, retry, search and drafts
- Message info with status times

**Implementation**

| Status | Source | Display |
|---|---|---|
| `PENDING` | Saved, or Mesh `QUEUED` | Waiting |
| `SENT` | Mesh `AWAITING_ACK` | Sent |
| `DELIVERED` | Mesh `DELIVERED` | Delivered |
| `READ` | Recipient's `READ` payload | Read |
| `UNCONFIRMED` | Mesh `UNCONFIRMED` | Sent, not confirmed |
| `EXPIRED` | Mesh `EXPIRED` | Not sent |
| `FAILED` | Encryption error | Failed |

- The UI observes only the database.
- Order by `sortKey`, then `senderId`. New `sortKey` = highest in the conversation + 1.
- A late update never moves a status backwards.
- Never disable Send because the recipient is out of range.
- Mesh messages expire after at most 10 minutes. When the recipient reappears within 24 hours, resend `EXPIRED` and `UNCONFIRMED` messages with a new `messageId` and the same `chatMessageId`. After 24 hours, offer manual retry.
- After an app restart, submit only messages not yet handed to Mesh.
- Deleting a `PENDING` message calls `cancel`.
- Limit messages to 3,000 bytes and page the history.

### F6. Groups
**Deliverables**
- Create, rename and leave group; add and remove members
- Group chat, member list and per-member delivery status

**Implementation**
- One admin, initially the creator. When the admin leaves, the next member in the list takes over.
- Each `GROUP_UPDATE` carries the full member list and a higher `version`; ignore older versions.
- A leaving member sends `GROUP_LEAVE` to the admin, who publishes the update.
- Send one envelope per member, each encrypted for that member with its own `messageId`.
- Show `DELIVERED` when all members have received it.

### F7. Local Database
**Deliverables**
- Encrypted schema, repositories and migrations
- Delete conversation

**Implementation**

| Table | Key fields |
|---|---|
| `profile` | peerId, userId, displayName |
| `contact` | peerId, userId, name, verified, blocked, lastSeen |
| `conversation` | id, type, targetId, unreadCount, draft |
| `message` | id, conversationId, senderId, body, sortKey, createdAt, status |
| `delivery` | envelopeId, messageId, peerId, status, updatedAt |
| `group_info` | id, name, adminId, version |
| `group_member` | groupId, peerId, position |

- Keep the database key protected by Android Keystore.

### F8. Notifications
**Deliverables**
- New-message notifications that open the correct chat
- Option to hide message text

**Implementation**
- Register `DeliverySink` in `Application.onCreate`, so messages arrive while the app is closed and the Mesh foreground service is running.
- Save the message before returning from the callback.
- Use local notifications; skip the chat already on screen.
- After a phone reboot, Mesh starts when the user opens the app.
- Ask the user to exempt the app from battery optimisation.

### F9. AI Chat
**Deliverables**
- Fixed "AI" contact and chat screen
- Web search toggle, clear context and status actions
- Waiting and failed states

**Implementation**
- Reuse the chat components and the normal send flow.
- Web search on adds `/web ` before the question; the other actions send `/reset` and `/status`.
- Show the reply as it arrives, as one complete message. Replies begin by quoting the question.
- Show "Busy" and "no web access" replies as normal messages.

### F10. Settings
**Deliverables**
- Theme, read receipts, notification privacy and wipe all data

**Implementation**
- Store preferences in DataStore.
- Wipe asks for confirmation, calls `mesh.stop()` and `clearSession` for each peer, then deletes the database, preferences and stored identity (deletion call needed from Identity).

---

## Testing
- Unit: status changes, resend after expiry, duplicate handling, ordering, group versions
- Database: queries and migrations
- UI: enrollment, messaging, groups, AI chat
- Device: notifications with the app closed, restart with pending messages
