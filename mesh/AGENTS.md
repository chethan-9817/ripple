# Ripple — Mesh Networking

## Scope

**Use Google Nearby Connections first** for Android ↔ Android and Android ↔ Windows. Start with the [Nearby integration guide](INTEGRATE_NEARBY.md) for the work order, existing PR files, team decisions and hardware checks. Keep the F1–F15 numbers stable.

Use `P2P_CLUSTER` and service ID `com.ripple.mesh`. Nearby connects immediate neighbours. Ripple forwards sealed frames across hops and confirms delivery per recipient. Require no shared router, internet, online login or running desktop for phone messaging.

If Windows interoperability fails the F13 trial, use direct BLE GATT for the affected link behind the same transport interface. Keep custom Wi-Fi Direct and Linux BlueZ outside the initial scope.

**Payload boundary** — Mesh accepts destination IDs and sealed bytes, forwards them unchanged and reports delivery outcomes. Identity verification and durable endpoint acceptance use injected interfaces. Timers, cache sizes and queue limits are proposed defaults for device testing.

## Stack

| Concern | Choice |
| --- | --- |
| Shared logic | Kotlin Multiplatform, `commonMain` |
| State and concurrency | Coroutines, `Flow`, `StateFlow`, one writer per link |
| Android | Google Play services Nearby Connections in `androidMain` |
| Windows | Google Nearby C++ helper owned by Desktop, with a pinned revision for hardware trials |
| Pending sends | SQLite-backed store behind `OutboxStore` |
| Testing | Fake transports, deterministic clock and packet fixtures |

## Source layout

Keep the existing `:mesh` module. Use `src/commonMain` for transport contracts, codec, routing and queue policy, `src/androidMain` for the Android adapter and `src/commonTest` for fakes and deterministic tests. Keep SDK types out of portable contracts. Coordinate Android service wiring, Desktop helper work and Security integration with their owners. Run `./gradlew :mesh:assemble :mesh:jvmTest :mesh:testAndroidHostTest` for implementation changes.

---

## Design

### Packet flow

1. Accept a sealed envelope for one destination. Persist the pending send before its first transmission.
2. Select an active link to the destination or a relay. Forward between verified neighbours under the same hop limit.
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

### F1. Nearby access and session lifecycle

**Deliverable** — Capability and permission events plus start and stop hooks.

- Check Google Play services availability, required permissions for the device and target SDK, and radio availability. Report actionable failures to Android. Follow [Nearby setup](https://developers.google.com/nearby/connections/android/get-started) for the manifest and runtime permission matrix.
- Android owns permission prompts and any ongoing `connectedDevice` foreground service. Start while visible with required permissions and notification. On stop or revocation stop affected advertising, discovery and connections, cancel timers and ignore stale callbacks. Restart only eligible work.

### F2. Nearby discovery and reachability

**Deliverable** — Advertising, discovery and a candidate registry.

- Use the same service ID and cluster strategy on each platform. Publish no names or message content. Agree on endpoint metadata before F13. Treat discovered IDs as temporary connection handles.
- Coalesce discovery on start, refresh, isolated send or last-link loss. Start with 10-second windows. Update last seen, remove lost candidates and expire stale unconnected candidates after 60 seconds. Discovery loss alone does not close an active connection.
- Publish verified peers by 16-byte node ID. Derive observed hops from F6 and expire indirect evidence after 60 seconds or next-hop loss.

### F3. Nearby connection lifecycle

**Deliverable** — One Android Nearby adapter with inbound and outbound connections.

- Handle discovery, request, initiation, authentication, acceptance or rejection, result and disconnection callbacks. Coordinate Nearby token verification with Android and Security before accepting. Never silently trust a discovered endpoint.
- Allow one pending request per endpoint, at most four unverified sessions per node and 30 seconds per setup phase. Resolve simultaneous requests consistently on both platforms. Retry transient failures through F12.
- On connection success start F5. Keep application traffic blocked until verification completes.

### F4. Two-way Nearby byte transfers

**Deliverable** — A bounded writer per link and complete frame receive events.

- Send exactly one encoded F6 frame per Nearby `BYTES` payload. Preserve the length prefix. Nearby handles lower-level fragmentation and medium selection. Reject other payload types, truncation and trailing bytes.
- Decode incoming bytes once on receipt. Correlate outgoing completion by session, endpoint and payload ID. Report one successful write on transfer success. Submission alone never counts. Report cancellation, failure or disconnect once and release capacity.
- Apply F14 limits and feed outcomes to F7–F11. Only F10 can confirm end-to-end delivery.

### F5. Peer verification and link selection

**Deliverable** — Verified neighbour registry and link state machine.

- Track `Discovered → Connecting → Verifying → Active → Disconnected`. Exchange HELLO and Identity-provided AUTH records. Activate only after offline verification. Close on unsupported version or failed proof.
- Bind each session to the verified node ID. Merge duplicate links by verified ID and keep the lower initiator nonce, then lower initiator ID. Do not select Nearby's underlying radio. On write failure retry the whole frame on an alternate verified link using the same attempt ID.

### F6. Packet protocol and validation

**Deliverables**

- Versioned binary codec, field definitions and shared Android/Windows fixtures.

**Implementation**

- Use the v1 wire format below. Validate length before allocating. Require exactly one frame per Nearby byte payload (6–8,196 bytes including prefix). Only HELLO and AUTH may precede link verification.
- Reject invalid versions, kinds, control sizes, lifetimes, empty routed payloads, received hop values above 3 and creation times over 60 seconds ahead. Drop expired packets (`now >= expiresAt`) on ingress, dequeue and restart. Use monotonic time for local timers.
- Identity binds version, kind, source, destination, message ID and timestamps to the sealed bytes. Relays preserve them. Derive previous hop from the link and observed distance from `4 - hopsLeft`.

#### Wire format

Unsigned integers use big-endian order. Encode `length:u32 | version:u8 | kind:u8 | body`. Length counts bytes after the prefix, from 2 to 8,192. Version is 1.

| Kind | Body |
| --- | --- |
| `HELLO=1` | Node ID (16 bytes), capability flags (1 byte), fresh nonce (16 bytes). Preserve v1 bits 0–2 for direct BLE, direct Wi-Fi Direct and desktop service. Nearby alone sets neither direct-radio bit |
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
- Exclude ingress, previously seen, pending and successfully used peers for this attempt. Decrement from the stored inbound budget for each outgoing copy. Route independently of the underlying radio.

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

- Send a best-effort LEAVE on normal exit. Handle Nearby disconnects, service loss and radio loss immediately. Ignore callbacks belonging to old sessions.
- Reset idle time on inbound activity. Probe silent links every 20 seconds and close after three missed replies. Remove the direct peer only after its last verified link closes.
- Reconnect with jittered delays doubling from 1 to 30 seconds. Stop on user disconnect, denied permission or failed verification. Reverify restored links and re-evaluate pending routes and queues.

### F13. Android to Windows interoperability

**Deliverable** — A repeatable phone ↔ Windows helper test followed by verified mesh delivery.

- Coordinate the C++ helper with Desktop. Test synthetic bytes and reconnect early using F2–F4. Run without shared Wi-Fi, then separately with Wi-Fi disabled. Record results before relying on Windows support.
- Apply F5–F10 unchanged. Expose the desktop capability after verification. Route through a phone using a previously shared verified desktop ID. The PC accepts addressed requests and does not relay.
- Send each sealed response part as new DATA with a distinct message ID addressed to the original sender. Route receipts independently in both directions. See the [integration guide](INTEGRATE_NEARBY.md) for fallback criteria.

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
- Compare repeated runs under matching conditions. Enable route reuse by default only if traffic falls without reducing delivery rate or increasing p95 latency. Record device model, OS, Nearby versions, radio settings and test conditions.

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
| Access and discovery · F1–F2 | Test missing Play services, denied permissions, revocation and shutdown. Repeat discovery 50 times and retain one candidate. Verify route expiry |
| Connections · F3 | Connect two phones offline. Exercise mutual requests, rejection, timeout and reconnect. Ignore stale callbacks |
| Bytes and verification · F4–F5 | Exchange bytes both ways. Reject failed proofs and pre-verification DATA. Drop a link mid-write and report one failure. Keep one logical peer on reconnect |
| Codec · F6 | Android and Windows decode identical fixtures. Test concatenated and truncated frames, 8,117 payload bytes, one byte over, expiry, malformed headers and wrong versions |
| Routing · F7–F8 | Force A → B → C over separate links. Add a cycle and a diamond. Confirm a single commit and no fifth hop. Remove B and retry through A → D → C |
| Outbox · F9 | Restart a sender, preserve retry budgets and test expiry, cancellation, oversized packets and queue overflow |
| Receipts · F10 | Lose an ACK and retry. Check one durable acceptance, a repeat receipt and one terminal event. Reject a wrong sender, failed commit and stale ACK |
| Temporary storage · F11 | Disconnect A after B receives DATA. Connect C within the holding window, then return A for the queued receipt. Repeat after timeout and after B restarts. Confirm no stale forwarding |
| Recovery · F12 | Simulate silent link loss and late callbacks. A restored session remains connected. A deliberate disconnect stops reconnect attempts |
| Desktop · F13 | Send phone A → phone B → Windows. Verify one acceptance per message ID, a multipart return path and recovery from a dropped Nearby link |
| Load and devices · F14–F15 | Saturate one link while another delivers. Check reserved capacity and redacted logs. Repeat on two phones, three phones and two phones plus Windows, including screen off, movement and process restart |

**Routing reference case** — Use links A–B, B–C, A–D, B–E and C–F. Start with empty caches. Send two A → C texts within 60 seconds, waiting for each receipt. With no loss and direct delivery preferred, expect 12 frame transmissions with bounded flooding and 9 with route reuse. Exclude discovery, link controls and lower-level fragments.
