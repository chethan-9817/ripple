# Ripple — Identity & Security 

## Scope: End-to-End Encryption Across Mesh Hops
Ripple encrypts messages **end-to-end (E2E)** between the origin and destination `PeerID` across single or multi-hop mesh relays. Intermediate relay nodes forward encrypted handshake and data packets without access to session keys or plaintext.

---

## 1. Cryptographic Identity & Backend-Signed Auth Binding
### Deliverables
- Local identity keypair generator (`Ed25519` for signing, `X25519` for key agreement).
- Enrollment proof-of-possession generator for both private keys.
- Backend-signed `IdentityCertificate` binary serializer, deserializer, and offline verifier.
- Pinned Ripple backend public key bundled in app/desktop builds.

### Implementation
- On first launch, generate a 256-bit master seed using a platform CSPRNG (`SecureRandom` on Android / JVM).
- Derive the static `Ed25519` signing keypair and `X25519` static keypair from the master seed using `HKDF-SHA256` with distinct domain-separation info strings (`ripple-sign-v1`, `ripple-dh-v1`).
- Compute a 16-byte `PeerID` as `SHA-256(Ed25519_Pub)[0..15]`.
- **Online Enrollment (after Google Auth):**
  1. App UI sends the verified Google ID token to the Ripple backend and receives a one-time `challenge` nonce plus an ephemeral `Backend_X25519_Pub`.
  2. The device proves possession of **both** private keys over `transcript = challenge || Ed25519_Pub || X25519_Pub`:
     - `Ed25519` signature of `transcript` using `Ed25519_Priv`.
     - `HMAC-SHA256(ECDH(X25519_Priv, Backend_X25519_Pub), transcript)`.
  3. The backend verifies the Google token and both proofs, then returns a signed `IdentityCertificate`:
     - `[userId | Ed25519_Pub | X25519_Pub | issuedAt | expiresAt | BackendSignature]`
- **Certificate Lifetime & Renewal:** Certificates are valid for **30 days** (`expiresAt = issuedAt + 30d`). App UI proactively renews silently whenever online and within **7 days** of expiry.
- **Offline Verification:** Peers verify incoming `IdentityCertificate` payloads offline using the pinned backend public key and reject expired certificates (`now > expiresAt`).

---

## 2. Secure Key Storage
### Deliverables
- Platform-specific `KeyVault` interface for Android and KMP Desktop.
- Key-wrapping utility for persisting the master seed and `IdentityCertificate`.
- Best-effort in-memory key zeroization helper.

### Implementation
- **Android:** Generate a non-exportable `AES-256-GCM` wrapping key in Android Keystore, explicitly requesting StrongBox with automatic fallback to TEE/software Keystore depending on device support. Encrypt the 256-bit master seed with this wrapping key and store ciphertext + IV in app-private storage.
- **KMP Desktop (AI/Web Search Node):** Store the master seed in the OS keyring/keystore (macOS Keychain, Windows DPAPI/Credential Manager, Linux Secret Service). If no OS keyring is available in a headless CLI environment, fall back to a local key file restricted to `0600` file permissions (unencrypted on disk unless the user supplies a passphrase, in which case encrypt with `AES-256-GCM` using an `Argon2id`-derived key).
- Keep active session keys in volatile RAM only (never persisted to disk) and overwrite key `ByteArray`s with zeros on session teardown (best-effort on JVM/Android).

---

## 3. Offline Shared Key Agreement (End-to-End Noise_XX Handshake)
### Deliverables
- `Noise_XX_25519_ChaChaPoly_SHA256` state machine operating over raw byte arrays.
- Handshake payload encoder/decoder carrying the `IdentityCertificate`.
- Ephemeral key lifecycle manager, timeout handler, and glare tie-breaker.

### Implementation
- Execute a 3-message **Noise_XX** handshake end-to-end between Initiator and Responder (relayed transparently by the Mesh layer) using `X25519` ephemeral and static keys.
- In the encrypted Noise handshake payloads (Message 2 from Responder, Message 3 from Initiator), carry the backend-signed `IdentityCertificate`. (No separate `Ed25519` signature over `X25519_Pub` is needed because the backend already signs `X25519_Pub` inside the certificate.)
- **Mandatory Identity Checks:** Verify the certificate's backend signature and `expiresAt`. **Abort unless the Noise static key equals the certificate's `X25519_Pub`, and the `PeerID` derived from the certificate's `Ed25519_Pub` equals the expected peer.**
- Immediately delete ephemeral `X25519` private keys once the handshake completes.
- Call Noise's built-in `Split()` function to produce two independent 256-bit directional transport keys (`tx_key`, `rx_key`).
- **Failure & Glare Handling:**
  - If any AEAD tag, certificate check, or identity binding check fails, abort and wipe handshake state immediately.
  - If a handshake message is lost and no response arrives within **15 seconds**, time out, wipe partial state, and allow the caller to retry with a fresh `initiateHandshake`.
  - If both peers initiate simultaneously (glare), resolve deterministically: the peer with the lexicographically **lower `PeerID`** remains Initiator; the peer with the higher `PeerID` drops its outgoing handshake state and processes the incoming Message 1 as Responder.

---

## 4. Text Packet Encryption & Decryption
### Deliverables
- Authenticated encryption/decryption engine (`ChaCha20-Poly1305`) for UTF-8 text payloads.
- Compact binary packet framing encoder/decoder.

### Implementation
- Encrypt outgoing UTF-8 text bytes *before* handing them to the Mesh layer using `ChaCha20-Poly1305` (256-bit key, 96-bit nonce, 128-bit Poly1305 tag).
- Encode the 64-bit monotonic counter in **little-endian** byte order (matching Noise's `ChaChaPoly` nonce format). Transmit only the 8-byte counter on the wire and reconstruct the 96-bit nonce locally as `[4-byte zero prefix | 8-byte little-endian counter]`, keeping crypto overhead to **24 bytes**:
  - `[Counter (8 bytes, LE) | Ciphertext (N bytes) | Poly1305 Tag (16 bytes)]`
- Because the default BLE ATT payload is 20 bytes, the Mesh layer handles BLE MTU negotiation and packet fragmentation/reassembly around this framed payload.
- Pass **immutable** end-to-end header fields (`SenderPeerID || ReceiverPeerID || ProtocolVersion`) as Associated Data (AAD). **Exclude** mutable relay fields (`TTL`, `HopCount`) from AAD so intermediate relays can update them without invalidating the tag.
- Decrypt incoming ciphertext on arrival; drop any packet that fails Poly1305 tag verification.

---

## 5. Replay & Spoofing Protection
### Deliverables
- Per-session monotonic 64-bit counter generator with re-key enforcement.
- Authenticated sliding-window replay detector.

### Implementation
- Increment the outgoing 64-bit counter by 1 for every encrypted packet. Never reset the counter under the same session key.
- **Re-key Limit:** Trigger a fresh Noise_XX handshake after **$2^{32}$ messages** sent/received or **24 hours** of session lifetime, whichever comes first. Refuse further encryption on the old session once the limit is reached.
- Maintain a per-peer 64-packet sliding window bitmap on the receiving side.
- **Verify `ChaCha20-Poly1305` authentication first**, and update the sliding window **only after** tag verification succeeds.
- Reject any packet with a counter already marked as seen or older than the sliding window floor.

---

## 6. Cross-Team Crypto API & Session Lifecycle
### Deliverables
- Single KMP shared interface (`RippleCrypto`) consumed by App UI, Mesh Network, and Desktop CLI teams.
- End-to-end session teardown hook.

### Implementation
- Expose a minimal, transport-agnostic API:
  - `getPublicKeys(): PublicKeyBundle` — returns `Ed25519_Pub`, `X25519_Pub`, and `PeerID` for **App UI** to submit during enrollment.
  - `createEnrollmentProof(challenge: ByteArray, serverX25519Pub: ByteArray): EnrollmentProof` — generates dual-key proof-of-possession for **App UI** to send to the backend.
  - `enrollIdentity(certificateBytes: ByteArray): PeerID` — validates and stores the backend-signed `IdentityCertificate`.
  - `initiateHandshake(peerId: PeerID): ByteArray` — generates Noise Message 1 for **Mesh** to deliver end-to-end.
  - `processHandshake(peerId: PeerID, payload: ByteArray): HandshakeResult` — returns next handshake bytes to send or `SessionReady(peerId: PeerID, userId: String)` containing the peer's verified `userId`.
  - `encryptPacket(peerId: PeerID, aad: ByteArray, plaintext: ByteArray): ByteArray` — encrypts text before **Mesh** transmission.
  - `decryptPacket(peerId: PeerID, aad: ByteArray, ciphertext: ByteArray): ByteArray` — decrypts text after **Mesh** reception.
  - `clearSession(peerId: PeerID)` — called when the **end-to-end session** explicitly closes or hits an idle timeout (not on every neighbouring BLE/Wi-Fi Direct link disconnect, since multi-hop routes can heal).