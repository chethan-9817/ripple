import { createHash, createPrivateKey, createPublicKey, sign, verify } from 'node:crypto'

export const CERTIFICATE_LIFE_MS = 30 * 24 * 60 * 60 * 1000
const BODY_BYTES = 96
export const CERTIFICATE_BYTES = BODY_BYTES + 64

/** Turns a raw 32-byte public key into a Node key. The curve is 'Ed25519' or 'X25519'. */
export function publicKeyFromRaw(curve, raw) {
  return createPublicKey({ key: { kty: 'OKP', crv: curve, x: raw.toString('base64url') }, format: 'jwk' })
}

export function rawPublicKey(key) {
  const publicKey = key.type === 'private' ? createPublicKey(key) : key
  return Buffer.from(publicKey.export({ format: 'jwk' }).x, 'base64url')
}

export function loadSigningKey(pem) {
  const key = createPrivateKey(pem)
  if (key.asymmetricKeyType !== 'ed25519') throw new Error('The signing key must be an Ed25519 key')
  return key
}

export function peerIdOf(ed25519) {
  return createHash('sha256').update(ed25519).digest().subarray(0, 16).toString('hex')
}

/**
 * userId (16) | Ed25519 key (32) | X25519 key (32) | issuedAt (8) | expiresAt (8) | signature (64)
 * Times are Unix milliseconds, big-endian. The signature covers everything before it.
 */
export function issueCertificate(signingKey, { userId, ed25519, x25519, issuedAt }) {
  const expiresAt = issuedAt + CERTIFICATE_LIFE_MS
  const times = Buffer.alloc(16)
  times.writeBigUInt64BE(BigInt(issuedAt), 0)
  times.writeBigUInt64BE(BigInt(expiresAt), 8)
  const body = Buffer.concat([Buffer.from(userId, 'hex'), ed25519, x25519, times])
  if (body.length !== BODY_BYTES) throw new Error('A certificate field has the wrong size')
  return { bytes: Buffer.concat([body, sign(null, body, signingKey)]), expiresAt }
}

/** What a phone does offline. Returns null if the certificate is not genuine. */
export function readCertificate(bytes, backendPublicKey) {
  if (bytes.length !== CERTIFICATE_BYTES) return null
  const body = bytes.subarray(0, BODY_BYTES)
  if (!verify(null, body, backendPublicKey, bytes.subarray(BODY_BYTES))) return null
  return {
    userId: body.subarray(0, 16).toString('hex'),
    ed25519: body.subarray(16, 48),
    x25519: body.subarray(48, 80),
    issuedAt: Number(body.readBigUInt64BE(80)),
    expiresAt: Number(body.readBigUInt64BE(88)),
  }
}
