# Adding Google Nearby Connections to Ripple Mesh

Start with [the Mesh specification](AGENTS.md). This guide maps that work onto
`integrate_mesh_pr` at `f44b24c`. That revision contains portable F6–F11 code
and tests. Its Android transport directory contains only a placeholder.
On a checkout without those files, integrate the existing PRs through the
team's normal merge process. Avoid copying their implementations.

**First milestone** — Two Android phones exchange a synthetic frame both ways
without a router or internet. Run the same experiment with the Windows C++
helper as early as possible. Windows interoperability is unverified.

## Suggested PR order

| Work | Where to start | Ready for review when |
| --- | --- | --- |
| F1–F2 · Access and discovery | In `mesh/src/androidMain`, wrap the Nearby client. Add the Play services Nearby dependency to the Android source set only. Coordinate versions and permission prompts with Android. | Missing permissions and unavailable Play services produce actionable states. Repeated discoveries create one candidate per endpoint. Stop releases resources. |
| F3–F4 · Connections and bytes | Implement one adapter for both directions. Use an internal transport interface and a test fake in `commonTest`. | A synthetic frame survives a round trip. A disconnect during a write produces one failure. Stale callbacks cannot complete a new write. |
| F13 · Windows trial | Desktop builds the pinned C++ helper. Mesh supplies a phone and test frames. Run alongside F3–F4. | Record the results below, including any fallback decision. |
| F5, F12 · Verification and recovery | Bind the session to a verified neighbour using the Security team's interface. Drive retries from one scheduler. | Reject invalid proofs, block DATA before verification and reverify after reconnect. |
| F6–F11 · Connect the existing code | Add thin adapters in `commonMain`. Keep each feature's existing tests and add a simulated end-to-end test. | A → B → C delivers once, a lost ACK triggers a retry and only a verified receipt confirms delivery. |
| F14–F15 · Load and devices | Apply queue limits before submitting writes. Run the [test matrix](AGENTS.md#testing-deliverables). | One congested peer cannot starve another. Record delivery rate, latency, traffic and failures. |

The first two PRs replace the planned custom BLE and Wi-Fi Direct work.
Keep Google SDK classes in `androidMain`. Use a test double for pending
Security or Desktop work. Keep unverified synthetic traffic in test builds.

## Connect one link to the existing code

Use `P2P_CLUSTER` and `com.ripple.mesh` for advertising and discovery on both
platforms. Map each temporary endpoint to a session. Serialize callbacks and
timer events through the mesh event loop. Discard events from old sessions.

| Feature | Files on the integration branch | Integration point |
| --- | --- | --- |
| F6 | `Packet.kt`, `PacketCodec.kt` | Decode exactly one frame per BYTES payload. Allow HELLO and AUTH during verification. Reject malformed frames before routing. |
| F7 | `MeshRouter.kt` | Supply verified neighbours to `route`. Send each `Write.frame` unchanged to its selected peer. Report each outcome once through `complete`. |
| F8 | `F8_INTEGRATION.md`, `F8Adapters.kt` | Remember the verified ingress neighbour for return paths. Invalidate hints when its last verified link closes. |
| F9 | `F9_INTEGRATION.md`, `OutboxStore.kt` | Preserve pending sends and original deadlines. Agree on the SQLite owner before wiring persistence. The fake store is test-only. |
| F10 | `F10_INTEGRATION.md`, `DeliveryReceiptCoordinator.kt` | Report the first completed write per round. Keep retry scheduling here. Coordinate real receipt verification and durable acceptance with Security and the receiving app. |
| F11 | `F11_INTEGRATION.md`, `RelayQueue.kt` | Pin held attempts with `setQueued`. On reconnect or capacity recovery use `resume` and preserve the remaining hop budget. Unpin on removal. |

**One outgoing write** — Track session, endpoint and Nearby payload ID against
the pending F7 write. Submission can fail immediately. Otherwise wait for a
terminal transfer update or disconnect. Complete the write once and release
capacity. A success means the next hop received bytes. Only a verified F10
receipt from the destination moves the message to `DELIVERED`.

**One incoming payload** — For BYTES, read the complete frame in
`onPayloadReceived`. Ignore the subsequent success callback for decoding.
For local DATA, verify and durably accept before returning an ACK. For relayed
DATA, preserve sealed bytes and let F7 apply the hop limit. Never ACK an ACK.

## Agree with Desktop and Security before production integration

The existing desktop proposal differs from the [v1 wire format](AGENTS.md#wire-format).
Use these Mesh constraints for fixtures and resolve the differences with the owners
before shipping. Keep the desktop helper responsible for byte transport only.

| Decision | Mesh requirement |
| --- | --- |
| Identity and connection direction | Use a verified 16-byte PeerID. Agree on endpoint metadata and a deterministic initiator rule. The desktop proposal assumes an 8-byte reserved lowest ID. Do not truncate IDs or depend on the PC always initiating. |
| Authentication | Agree on Nearby token verification for an unattended PC and on the HELLO/AUTH exchange. A discovered name or endpoint ID cannot prove identity. |
| Packets | Use DATA and ACK with four initial hops. Preserve the v1 length prefix. A maximum frame is 8,196 bytes including the prefix. |
| Retention | Wire lifetime is at most 600 seconds. A 24-hour desktop job or history record cannot extend an expired frame or ACK. Agree on application-level retry and duplicate handling for longer outages. |
| Replies | Send a reply as new DATA to the original sender, with its own message ID. Confirm Android can decode the sealed application payload. Keep AI and search outside Mesh. |

## Windows trial and fallback

Record the phone model, Android and Play services versions, Windows build,
Bluetooth and Wi-Fi adapters, C++ commit, radio settings and results. Keep
private content and persistent IDs out of logs.

1. With internet disconnected and no shared network, discover, authenticate,
   exchange synthetic bytes in both directions and compare the received bytes.
2. Repeat with Wi-Fi switched off. Record permission or radio errors separately.
3. Leave range during a transfer, return, reconnect and verify a fresh session.
   Repeat with two phones connected to the PC.
4. After F5–F11 integration, force phone A → phone B → PC with no direct A–PC
   link. Confirm a verified receipt and a separately delivered reply.

If the helper cannot build or the direct link repeatedly fails the required
offline, two-way or reconnect checks, record the reproduction and coordinate
a direct BLE GATT adapter for the affected phone–PC link. Keep Nearby on
working phone links. Agree on service UUIDs, fragment layout, MTU handling
and reassembly limits before implementing either side. Repeat the same tests.
A routing or receipt failure after successful byte exchange belongs in the
mesh integration tests.

## Verification and references

Run `./gradlew :mesh:assemble :mesh:jvmTest :mesh:testAndroidHostTest`.
After dependency or integration changes also run
`./gradlew :androidApp:assembleDebug :desktopApp:classes`. Report simulated
checks separately from hardware results.

- [Nearby strategies](https://developers.google.com/nearby/connections/strategies)
- [Android setup and permissions](https://developers.google.com/nearby/connections/android/get-started)
- [Connection authentication](https://developers.google.com/nearby/connections/android/manage-connections)
- [BYTES and transfer callbacks](https://developers.google.com/nearby/connections/android/exchange-data)
- [Google Nearby C++ build instructions](https://github.com/google/nearby/blob/main/connections/README.md)
