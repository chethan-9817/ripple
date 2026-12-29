import { createHmac, diffieHellman, timingSafeEqual, verify } from 'node:crypto'
import { publicKeyFromRaw } from './certificate.js'

export const PROOF_BYTES = 96

/**
 * Checks that the phone holds both private keys.
 * proof = Ed25519 signature (64) | HMAC-SHA256 keyed with the X25519 shared secret (32)
 * Both cover: challenge | Ed25519 key | X25519 key
 */
export function isValidProof({ proof, challenge, ed25519, x25519, serverPrivateKey }) {
  if (proof.length !== PROOF_BYTES) return false
  const transcript = Buffer.concat([challenge, ed25519, x25519])
  try {
    if (!verify(null, transcript, publicKeyFromRaw('Ed25519', ed25519), proof.subarray(0, 64))) return false
    const secret = diffieHellman({
      privateKey: serverPrivateKey,
      publicKey: publicKeyFromRaw('X25519', x25519),
    })
    const expected = createHmac('sha256', secret).update(transcript).digest()
    return timingSafeEqual(expected, proof.subarray(64))
  } catch {
    // A key that is not a usable point on its curve.
    return false
  }
}
