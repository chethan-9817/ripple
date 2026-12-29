import { generateKeyPairSync } from 'node:crypto'
import { mkdirSync, writeFileSync } from 'node:fs'
import { dirname } from 'node:path'
import { rawPublicKey } from './certificate.js'

const file = process.env.SIGNING_KEY_FILE ?? 'data/signing-key.pem'
const { privateKey } = generateKeyPairSync('ed25519')
mkdirSync(dirname(file), { recursive: true })
try {
  // 'wx' refuses to overwrite: replacing the key makes every issued certificate invalid.
  writeFileSync(file, privateKey.export({ type: 'pkcs8', format: 'pem' }), { flag: 'wx', mode: 0o600 })
} catch (error) {
  if (error.code !== 'EEXIST') throw error
  console.error(`${file} already exists. Nothing was changed.`)
  process.exit(1)
}
console.log(`Private key saved to ${file}. Back it up and keep it secret.`)
console.log(`Public key to pin in the apps: ${rawPublicKey(privateKey).toString('hex')}`)
