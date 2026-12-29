import { generateKeyPairSync, randomBytes } from 'node:crypto'
import { issueCertificate, peerIdOf, rawPublicKey } from './certificate.js'
import { InvalidTokenError } from './google.js'
import { isValidProof } from './proof.js'

const CHALLENGE_LIFE_MS = 5 * 60 * 1000
const MAX_PENDING = 10_000

/** A refusal with the HTTP status to send. */
export class RequestError extends Error {
  constructor(status, code) {
    super(code)
    this.status = status
    this.code = code
  }
}

/** Start with a Google token, or renew a known identity. Either way both keys must be proven. */
export class EnrollmentService {
  #pending = new Map()

  constructor({ store, google, signingKey, now = Date.now }) {
    this.store = store
    this.google = google
    this.signingKey = signingKey
    this.now = now
  }

  async start({ idToken, ed25519, x25519 }) {
    let googleId
    try {
      googleId = await this.google.verify(idToken)
    } catch (error) {
      if (error instanceof InvalidTokenError) throw new RequestError(401, 'invalid_token')
      throw new RequestError(503, 'google_unreachable')
    }
    return this.#challenge({ googleId, ed25519, x25519 })
  }

  startRenewal({ ed25519, x25519 }) {
    const known = this.store.findIdentity(peerIdOf(ed25519))
    if (!known || !x25519.equals(known.x25519)) throw new RequestError(403, 'not_enrolled')
    return this.#challenge({ userId: known.userId, ed25519, x25519 })
  }

  finish(id, proof) {
    const pending = this.#pending.get(id)
    // Each challenge gets one try.
    this.#pending.delete(id)
    if (!pending || pending.expiresAt < this.now()) throw new RequestError(410, 'challenge_expired')
    if (!isValidProof({ ...pending, proof })) throw new RequestError(403, 'invalid_proof')

    const { ed25519, x25519 } = pending
    const userId = pending.userId ?? this.store.userIdFor(pending.googleId)
    const issuedAt = this.now()
    const certificate = issueCertificate(this.signingKey, { userId, ed25519, x25519, issuedAt })
    this.store.saveIdentity({ peerId: peerIdOf(ed25519), userId, ed25519, x25519, issuedAt })
    return { certificate: certificate.bytes, userId, expiresAt: certificate.expiresAt }
  }

  #challenge(request) {
    const now = this.now()
    // The oldest come first, so stop at the first one still valid.
    for (const [id, pending] of this.#pending) {
      if (pending.expiresAt >= now) break
      this.#pending.delete(id)
    }
    if (this.#pending.size >= MAX_PENDING) throw new RequestError(503, 'busy')

    const { privateKey, publicKey } = generateKeyPairSync('x25519')
    const id = randomBytes(16).toString('hex')
    const challenge = randomBytes(32)
    this.#pending.set(id, {
      ...request,
      challenge,
      serverPrivateKey: privateKey,
      expiresAt: now + CHALLENGE_LIFE_MS,
    })
    return { id, challenge, serverPublicKey: rawPublicKey(publicKey) }
  }
}
