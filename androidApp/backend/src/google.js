import { createPublicKey, verify } from 'node:crypto'

const KEYS_URL = 'https://www.googleapis.com/oauth2/v3/certs'
const ISSUERS = ['https://accounts.google.com', 'accounts.google.com']
const CLOCK_SKEW_SECONDS = 60
const KEYS_LIFE_MS = 60 * 60 * 1000
const MIN_REFETCH_MS = 60 * 1000

export class InvalidTokenError extends Error {}

async function fetchGoogleKeys() {
  const response = await fetch(KEYS_URL, { signal: AbortSignal.timeout(10_000) })
  if (!response.ok) throw new Error(`Google keys: HTTP ${response.status}`)
  return (await response.json()).keys
}

function decodePart(part) {
  try {
    const value = JSON.parse(Buffer.from(part, 'base64url').toString('utf8'))
    if (value !== null && typeof value === 'object') return value
  } catch {
    // Handled below.
  }
  throw new InvalidTokenError('Not a token')
}

/** Checks Google ID tokens that were issued for [clientId]. */
export class GoogleVerifier {
  #keys = new Map()
  #fetchedAt = -Infinity

  constructor({ clientId, now = Date.now, fetchKeys = fetchGoogleKeys }) {
    this.clientId = clientId
    this.now = now
    this.fetchKeys = fetchKeys
  }

  /** Returns Google's permanent ID for the account, or throws InvalidTokenError. */
  async verify(idToken) {
    const parts = idToken.split('.')
    if (parts.length !== 3) throw new InvalidTokenError('Not a token')
    const header = decodePart(parts[0])
    const claims = decodePart(parts[1])
    if (header.alg !== 'RS256' || typeof header.kid !== 'string') throw new InvalidTokenError('Wrong algorithm')

    const key = await this.#keyFor(header.kid)
    const signed = Buffer.from(`${parts[0]}.${parts[1]}`)
    if (!key || !verify('RSA-SHA256', signed, key, Buffer.from(parts[2], 'base64url'))) {
      throw new InvalidTokenError('Bad signature')
    }

    const seconds = this.now() / 1000
    if (!ISSUERS.includes(claims.iss)) throw new InvalidTokenError('Wrong issuer')
    if (claims.aud !== this.clientId) throw new InvalidTokenError('Meant for another app')
    if (typeof claims.exp !== 'number' || claims.exp + CLOCK_SKEW_SECONDS < seconds) {
      throw new InvalidTokenError('Expired')
    }
    if (typeof claims.sub !== 'string' || claims.sub === '') throw new InvalidTokenError('No account')
    return claims.sub
  }

  async #keyFor(kid) {
    const age = this.now() - this.#fetchedAt
    // Google changes its keys now and then, so an unknown one is worth another look.
    if (age > KEYS_LIFE_MS || (!this.#keys.has(kid) && age > MIN_REFETCH_MS)) {
      const keys = await this.fetchKeys()
      this.#keys = new Map(keys.map((jwk) => [jwk.kid, createPublicKey({ key: jwk, format: 'jwk' })]))
      this.#fetchedAt = this.now()
    }
    return this.#keys.get(kid)
  }
}
