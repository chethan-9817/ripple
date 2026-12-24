# Ripple — Mesh Networking

## Scope

Offline text messaging between Android phones and a Linux desktop. Ripple discovers peers, connects over BLE or Wi-Fi Direct, forwards sealed packets across multiple hops and reports delivery per recipient.

**Target** — Android-to-Android over BLE and Wi-Fi Direct. Android-to-Linux over BLE, directly or through relays. No router, internet access or online login is required for mesh transport.

**Payload boundary** — Mesh accepts destination IDs and sealed bytes, forwards them unchanged and reports delivery outcomes. Identity verification and durable endpoint acceptance use injected interfaces. Timers, cache sizes and queue limits are proposed defaults for device testing.

## Stack

| Concern | Choice |
| --- | --- |
| Shared logic | Kotlin Multiplatform, `commonMain` |
| State and concurrency | Coroutines, `Flow`, `StateFlow`, one writer per link |
| Android BLE | `BluetoothLeScanner`, `BluetoothLeAdvertiser`, GATT client and server |
| Android Wi-Fi Direct | `WifiP2pManager`, DNS-SD, TCP sockets |
| Linux | Kotlin/JVM, BlueZ over D-Bus, CLI test endpoint |
| Pending sends | SQLite-backed store behind `OutboxStore` |
| Testing | Fake transports, deterministic clock and packet fixtures |

## Modules

| Module | Contents |
| --- | --- |
| `:mesh-api` | Client, peer snapshots, delivery events and platform interfaces |
| `:mesh-core` | Codec, routing, deduplication, queue policy and timers |
| `:mesh-android` | BLE and Wi-Fi Direct adapters, radio capability checks |
| `:mesh-linux` | BlueZ adapter, local storage adapter and desktop service bridge |
| `:mesh-test` | Simulated links, packet fixtures, fake clock and failure injection |

---

## Design

### Packet flow

1. Accept a sealed envelope for one destination. Persist the pending send before its first transmission.
2. Select an active link to the destination or a relay. Forward across BLE and Wi-Fi Direct under the same hop limit.
3. At the destination, call the verification and acceptance interfaces. Generate an authenticated delivery receipt after durable acceptance.
4. Return the receipt through the mesh. Verify it at the sender and clear the pending send.

### Interfaces

| Interface | Contract |
| --- | --- |
| `MeshClient` | `start()`, `stop()`, `discover()`, `send(envelope)`, `cancel(messageId)`, peer and delivery streams |
| `Transport` | Discover, connect, disconnect, send a frame and emit link, receive and error events |
| `IdentityPort` | Authenticate links, verify envelopes, create and verify receipts |
| `OutboxStore` | Enqueue once, claim due packets, persist attempts, expire and remove |
| `DeliverySink` | Return `Accepted`, `AlreadyAccepted` or `Rejected` after endpoint processing |

### Network states

| Peer state | Routing evidence |
| --- | --- |
| `DIRECT` | At least one verified active link |
| `MULTI_HOP` | Recent verified traffic via an active next hop, with last observed hop count |
| `UNKNOWN` | No current route evidence. Discovery candidates remain separate |

| Send state | Trigger |
| --- | --- |
| `QUEUED` | Pending envelope committed |
| `AWAITING_ACK` | First complete outbound frame written |
| `DELIVERED` | Verified receipt from the intended destination |
| `UNCONFIRMED` | Deadline reached after at least one completed write |
| `EXPIRED` | Deadline reached without a completed write |
| `CANCELLED` | Pending local transmission cancelled |

---

## Core Features

### F1. Radio access and session lifecycle

**Deliverables**

- Capability checks, permission events and session lifecycle hooks.

**Implementation**

- Probe scanning, advertising, GATT server and Wi-Fi P2P separately. Emit `Ready`, `Unsupported`, `RadioOff` or `PermissionRequired` for each.
- Check Bluetooth scan, advertise and connect access on Android 12+, nearby Wi-Fi access on Android 13+, applicable legacy location permissions, P2P Location Mode and applicable local network access. Declare network, Wi-Fi and socket permissions.
- For an ongoing Android session, use a `connectedDevice` foreground service started while visible with the required permissions and service notification. Suspend affected links on revocation. On stop, release scans, callbacks, timers and sockets. Resume eligible work on restart.

### F2. Nearby discovery and reachability

**Deliverables**

- BLE and Wi-Fi Direct discovery adapters, candidate registry and observable peer list.

**Implementation**

- Advertise only a connectable Ripple service UUID over BLE. Filter scans by UUID. Scan for up to 10 seconds on start, refresh, an isolated send or loss of the last link. Coalesce triggers and stop early on a match. Support scan-only devices.
- On demand, register and query `_ripple._tcp` via Wi-Fi Direct DNS-SD with protocol version and temporary instance ID. Omit usernames and content.
- Update signal strength and last seen per temporary endpoint. Expire unconnected candidates after 60 seconds. Publish verified peers by node ID. Derive observed hops from F6 and expire indirect evidence after 60 seconds or next-hop loss.

### F3. Two-way BLE communication

**Deliverables**

- GATT transport, common service and RX/TX UUID registry, fragment assembler.

**Implementation**

- The advertising phone hosts GATT. The client discovers the service and enables TX notifications through the client configuration descriptor. Use RX writes with response and TX notifications. Serialize operations and wait for completion callbacks.
- Use ATT MTU 23 until a successful update. Freeze fragment capacity per transfer at `min(ATT_MTU - 3, 512) - 6` bytes. Prefix each fragment with unsigned 16-bit transfer ID, zero-based index and count in network order.
- Allow one inbound assembly per link. Start on index zero. Ignore identical repeats. Discard gaps, conflicts, changed counts, empty fragments, counts outside 1–586 or totals above 8,196 bytes. Reset on new transfer, disconnect or 10 seconds of inactivity.

### F4. Wi-Fi Direct communication

**Deliverables**

- Group manager, framed TCP transport and owner-loss recovery.

**Implementation**

- Connect through `WifiP2pManager.connect()`. Handle consent, cancellation and busy states. On a connection change, call `requestConnectionInfo()` and wait for `groupFormed`.
- The owner listens on the P2P interface at TCP port `45831`. Clients dial the reported `groupOwnerAddress`. Use one full-duplex socket per client and route between clients through the owner.
- On group loss, close affected sockets and rediscover. Preserve BLE links. Require no simultaneous membership in multiple Wi-Fi Direct groups.

### F5. Peer verification and transport selection

**Deliverables**

- Verified neighbour registry, link state machine and automatic failover.

**Implementation**

- Track `Discovered → Connecting → Verifying → Active → Disconnected`. Allow one pending connection per endpoint and transport, at most four unverified sessions per node and 30 seconds per setup phase.
- Exchange HELLO and Identity-provided AUTH records. Activate only after offline verification. Close the link on an unsupported version or failed identity proof.
- Merge links by verified ID. For simultaneous connections on one radio keep the lower initiator nonce, then lower initiator ID. Prefer a healthy existing Wi-Fi link, otherwise BLE. On write failure retry the whole frame on an alternate verified link using the same attempt ID.

### F6. Packet protocol and validation

**Deliverables**

- Versioned binary codec, field definitions and shared Android/Linux fixtures.

**Implementation**

- Use the v1 wire format below. Validate length before allocating. Read exactly one frame from TCP or a completed BLE assembly. Only HELLO and AUTH may precede link verification.
- Reject invalid versions, kinds, control sizes, lifetimes, empty routed payloads, received hop values above 3 and creation times over 60 seconds ahead. Drop expired packets (`now >= expiresAt`) on ingress, dequeue and restart. Use monotonic time for local timers.
- Identity binds version, kind, source, destination, message ID and timestamps to the sealed bytes. Relays preserve them. Derive previous hop from the link and observed distance from `4 - hopsLeft`.

#### Wire format

Unsigned integers use big-endian order. Encode `length:u32 | version:u8 | kind:u8 | body`. Length counts bytes after the prefix, from 2 to 8,192. Version is 1.

| Kind | Body |
| --- | --- |
| `HELLO=1` | Node ID (16 bytes), capability flags (1 byte), fresh nonce (16 bytes). Bits 0–2 indicate BLE, Wi-Fi Direct and desktop service |
| `AUTH=2` | Opaque Identity handshake record |
| `PING=3`, `PONG=4` | Matching 4-byte probe ID |
| `LEAVE=5` | Empty |
| `DATA=6`, `ACK=7` | Routed body below. All other kinds stay on one link |

| Routed field in order | Bytes | Rule |
| --- | ---: | --- |
| `sourceId`, `destinationId` | 16 each | Origin and final recipient |
| `messageId` | 16 | Unique per original send, stable across retries and echoed by ACK |
| `attemptId` | 16 | Fresh per source transmission round or new ACK |
| `createdAt`, `expiresAt` | 4 each | UTC epoch seconds, lifetime 1–600 seconds, default 600 |
| `hopsLeft` | 1 | Start at 4, decrement once per link traversal |
| `protectedPayload` | 1–8,117 | Sealed text envelope or delivery receipt |

### F7. Multi-hop routing and duplicate control

**Deliverables**

- Transport-independent router, hop limit and per-attempt forwarding records.

**Implementation**

- Apply the same routing rules to DATA and ACK. Cache `(sourceId, attemptId)` at origin and first receipt. Drop repeat copies and record additional incoming neighbours. Expire with the packet. Cap at 4,096 records, evicting oldest unpinned first. Pin queued records.
- Process a local destination even at zero remaining hops. Otherwise stop at zero. Try a direct verified link, then F8, then controlled flooding to eligible neighbours.
- Exclude ingress, previously seen, pending and successfully used peers for this attempt. Decrement from the stored inbound budget for each outgoing copy. Permit BLE-to-Wi-Fi forwarding in either direction.

### F8. Return paths and route reuse

**Deliverables**

- Reverse-path cache, short-lived next-hop hints and fallback policy.

**Implementation**

- At first receipt of each DATA attempt, retain the incoming neighbour under `(sourceId, destinationId, messageId)` until expiry. Prefer that neighbour for a matching ACK when the sender is not directly connected.
- At the origin, learn a route from the incoming neighbour of a verified matching ACK. Reuse for up to 60 seconds. Limit each cache to 512 entries. Invalidate on link loss.
- Skip stale, congested or ineligible hints. Fall back to F7 after local failure. Clear the sender’s hint on receipt timeout and bypass it on the next retry.

### F9. Offline sender outbox

**Deliverables**

- Persistent outbound queue, expiry checks and restart recovery.

**Implementation**

- Store each local sealed envelope by source, destination and message ID with deadline, attempt count, state and next retry time. Use a single scheduler. Persist successful claims and recover interrupted claims on restart.
- Cap the outbox at 200 entries or 1 MiB. Purge expired entries first. Return `QueueFull` if the new frame still cannot fit. Reject oversized envelopes before enqueueing.
- On startup restore unexpired entries without resetting deadlines or attempts. On cancellation, delivery or expiry, commit the terminal state and remove the pending bytes together.

### F10. Delivery receipts and retransmission

**Deliverables**

- End-to-end ACK handler, automatic retry scheduler and delivery events.

**Implementation**

- Pass verified DATA to `DeliverySink` using the unique key `(sourceId, messageId)`. Require durable duplicate detection through expiry, including restarts. Return a protected ACK on Accepted or AlreadyAccepted. Send none on rejection or failed storage. Never ACK an ACK.
- Reverse the source and destination IDs, echo the message ID, generate a fresh attempt ID and cap ACK expiry at the DATA deadline. Accept only a verified receipt from the intended recipient for an active matching message. Ignore duplicate and late receipts.
- Count one attempt when the first complete frame in a round is written, regardless of fan-out. Retry after 15, 30 and 60 seconds with fresh attempt IDs. Pause while isolated. Resume eligible work on reconnect. After four sends, listen for receipts until expiry.
- Cancel pending retries on confirmation. Preserve terminal outcomes. Expose link write and relay enqueue as diagnostics only.

### F11. Temporary store-and-forward

**Deliverables**

- Bounded in-memory relay queue and topology-triggered forwarding.

**Implementation**

- When no eligible link exists, hold forwardable DATA and pending ACKs for up to 120 seconds or the remaining packet lifetime, whichever is shorter. Never hold a non-local packet with zero remaining hops.
- Limit the queue to 64 frames or 256 KiB per node, reserving eight slots and 32 KiB for ACKs. Remove expired entries first. Reject and count excess traffic.
- When a neighbour joins or capacity returns, rerun F7 for the retained copy without treating it as a newly received duplicate. Preserve the hop budget and forwarding history. Remove on successful handoff, expiry or session stop.

### F12. Peer departure and recovery

**Deliverables**

- Idle probes, connection cleanup and reconnect scheduler.

**Implementation**

- Send a best-effort LEAVE on normal exit. Handle socket closure, GATT disconnection and radio loss immediately. Ignore callbacks belonging to old sessions.
- Reset idle time on inbound activity. Probe silent links every 20 seconds and close after three missed replies. Remove the direct peer only after its last verified link closes.
- Reconnect with jittered delays doubling from 1 to 30 seconds. Stop on user disconnect, denied permission or failed verification. Reverify restored links and re-evaluate pending routes and queues.

### F13. Mobile-to-desktop communication

**Deliverables**

- Linux/JVM BlueZ transport, CLI test endpoint and bidirectional packet exchange.

**Implementation**

- Use BlueZ over D-Bus as a BLE central. Filter discovery by the Ripple UUID, connect to an advertising Android phone and wait for GATT service resolution. Subscribe with `StartNotify` on TX and call `WriteValue` with response on RX.
- Reuse the same fragment framing, HELLO, offline verification, node IDs, routing and receipts as Android. Expose the verified desktop capability to directly connected peers. Route from other nodes using a previously shared desktop ID.
- Deliver sealed requests to the desktop endpoint. Send each sealed response frame as new DATA addressed to the original sender. Require a distinct message ID per response part. Route acknowledgements independently in both directions.

### F14. Traffic limits and diagnostics

**Deliverables**

- Bounded link queues, fair scheduling and aggregate counters.

**Implementation**

- Limit each outbound link to 32 frames with four slots reserved for control and ACKs. Cap live outbound buffers at 1 MiB per node, reserving 64 KiB for control and ACKs.
- Rotate traffic sources per link. Admit 16 new relay frames per second per neighbour with a burst of 32. Limit PINGs separately to eight per second. Defer local sends and count relay drops under congestion.
- Record queue peaks, retries, duplicate drops, disconnects, frame errors, clock rejections and receipt latency. Exclude content, raw frames, keys and persistent peer identifiers.

### F15. Reliability and efficiency measurements

**Deliverables**

- Repeatable simulation suite, hardware test matrix and benchmark report.

**Implementation**

- Replay identical workloads with bounded flooding alone and with F8 enabled. Use fixed topologies, a fake clock and repeatable loss, partitions, reordering and delay.
- Measure unique recipient commits and verified receipts per submitted message separately. Record median and p95 receipt latency, bytes per unique delivery including retries and ACKs, hops, drops, scan duration and energy where measurable. Report zero-delivery runs separately.
- Compare repeated runs under matching conditions. Enable route reuse by default only if traffic falls without reducing delivery rate or increasing p95 latency. Record model, OS, MTU, radio roles and test conditions.

---

## Additional Ideas (after core features)

| Feature | Deliverable | Implementation |
| --- | --- | --- |
| Multi-hop service discovery | Automatic desktop lookup | Relay verified service announcements with short expiry, a hop limit and rate control |
| Adaptive link selection | Per-link delivery cost estimate | Compare recent write latency, error rate and queue depth. Require a sustained improvement before switching |
| Adaptive retry timing | Per-route retry interval | Estimate receipt round-trip time from confirmed sends, bound the delay and reset estimates after route changes |

## Testing Deliverables

| Test | Acceptance criteria |
| --- | --- |
| API and permissions · F1–F2 | Deny Wi-Fi and exchange BLE text. Repeat an advertisement 50 times and retain one candidate. Verify route expiry, permission revocation and service shutdown |
| BLE · F3 | Exchange both directions at MTU 23 and a larger MTU. Repeat, drop and corrupt fragments. Deliver complete original bytes once and no partial payload |
| Wi-Fi and failover · F4–F5 | Exchange text without a router. Drop the group owner mid-send, continue on verified BLE and keep one logical peer |
| Codec · F6 | Android and Linux decode identical fixtures. Test split and combined TCP reads, a payload of 8,117 bytes, one byte over, expiry, malformed headers and wrong versions |
| Routing · F7–F8 | Force A → B → C across both radios. Add a cycle and a diamond. Confirm a single commit and no fifth hop. In a separate test, remove B and retry through A → D → C |
| Outbox · F9 | Restart a sender, preserve retry budgets and test expiry, cancellation, oversized packets and queue overflow |
| Receipts · F10 | Lose an ACK and retry. Check one durable acceptance, a repeat receipt and one terminal event. Reject a wrong sender, failed commit and stale ACK |
| Temporary storage · F11 | Disconnect A after B receives DATA. Connect C within the holding window, then return A for the queued receipt. Repeat after timeout and after B restarts. Confirm no stale forwarding |
| Recovery · F12 | Simulate silent link loss and late callbacks. A restored session remains connected. A deliberate disconnect stops reconnect attempts |
| Desktop · F13 | Send phone A → phone B → Linux. Verify one acceptance per message ID, a multipart return path and recovery from a dropped BLE link |
| Load and devices · F14–F15 | Saturate one link while another delivers. Check reserved capacity and redacted logs. Repeat on two phones, three phones and two phones plus Linux, including screen off, movement and process restart |

**Routing reference case** — Use links A–B, B–C, A–D, B–E and C–F. Start with empty caches. Send two A → C texts within 60 seconds, waiting for each receipt. With no loss and direct delivery preferred, expect 12 frame transmissions with bounded flooding and 9 with route reuse. Exclude discovery, link controls and BLE fragments.
