# Ripple login server

Checks a Google sign-in and issues the identity certificate from `security/AGENTS.md`. It is used only for login and renewal. Messages never pass through it.

It needs Node 24 or newer and has no other dependencies.

## Set up

1. In [Google Cloud](https://console.cloud.google.com/), set up the OAuth consent screen, then create two OAuth client IDs in the same project:
   - **Web application**: this is the ID that the server and the app both use.
   - **Android**: package name `com.example.ripple` and the SHA-1 of the key that signs the app. Nothing needs to be copied from this one.
2. Create the signing key, once:
   ```
   npm run keygen
   ```
   It prints a public key. Give that to the Security and Desktop teams to pin.
3. Start the server from this folder:
   ```
   GOOGLE_CLIENT_ID=your-web-client-id npm start
   ```
   In PowerShell: `$env:GOOGLE_CLIENT_ID="your-web-client-id"; npm start`
4. Host it behind HTTPS. Android blocks plain `http://` by default.
5. Put the address in `src/release/kotlin/com/example/ripple/di/ServiceModule.kt`:
   ```kotlin
   single { AppConfig(backendUrl = "https://...") }
   ```
   The web client ID is already in `AppConfig.kt`. Change it there if you make a new one.

| Setting | Default |
|---|---|
| `GOOGLE_CLIENT_ID` | none, required |
| `SIGNING_KEY_FILE` | `data/signing-key.pem` |
| `DATABASE_FILE` | `data/ripple.db` |
| `PORT` | `8080` |

**Keep `data/` safe.** It must survive restarts, so use a host with a permanent disk, and back it up. Anyone with the signing key can pretend to be any user. If the key is lost, everyone has to sign in again with new app builds. Git ignores this folder.

Run one copy of the server only. Open challenges are kept in memory.

## Test

```
npm test
```

## Requests

All bytes are lowercase hex. All requests are `POST` with JSON.

| Path | Send | Get |
|---|---|---|
| `/v1/enrollments` | `idToken`, `ed25519`, `x25519` | `id`, `challenge`, `serverPublicKey` |
| `/v1/renewals` | `ed25519`, `x25519` | the same |
| `/v1/challenges/{id}` | `proof` | `certificate`, `userId`, `expiresAt` |

A challenge lasts 5 minutes and works once. `GET /health` shows whether the server is running.

## Formats the Security team must match

`security/AGENTS.md` lists the fields but not their sizes. These are our choices, so agree on them before building the real identity service.

**Certificate, 160 bytes**

| Field | Bytes |
|---|---|
| userId, random | 16 |
| Ed25519 public key | 32 |
| X25519 public key | 32 |
| issuedAt, Unix milliseconds, big-endian | 8 |
| expiresAt, Unix milliseconds, big-endian | 8 |
| Ed25519 signature of everything above | 64 |

**Proof, 96 bytes**: the Ed25519 signature (64), then the HMAC-SHA256 (32). Both cover `challenge | Ed25519 key | X25519 key`. The HMAC key is the raw X25519 shared secret.

## Limits

- There is no rate limiting. Add it at the HTTPS proxy before opening the server to the public.
- There is no way to revoke a certificate early. Deleting a row from `identity` only stops its renewal.
- Renewal does not check whether the Google account still exists.
