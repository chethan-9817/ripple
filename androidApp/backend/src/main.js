import { mkdirSync, readFileSync } from 'node:fs'
import { dirname } from 'node:path'
import { loadSigningKey, rawPublicKey } from './certificate.js'
import { EnrollmentService } from './enrollment.js'
import { GoogleVerifier } from './google.js'
import { createBackend } from './server.js'
import { Store } from './store.js'

const clientId = process.env.GOOGLE_CLIENT_ID
if (!clientId) {
  console.error('Set GOOGLE_CLIENT_ID to the web client ID from Google Cloud.')
  process.exit(1)
}
const keyFile = process.env.SIGNING_KEY_FILE ?? 'data/signing-key.pem'
const databaseFile = process.env.DATABASE_FILE ?? 'data/ripple.db'
const port = Number(process.env.PORT ?? 8080)

const signingKey = loadSigningKey(readFileSync(keyFile))
mkdirSync(dirname(databaseFile), { recursive: true })
const service = new EnrollmentService({
  store: new Store(databaseFile),
  google: new GoogleVerifier({ clientId }),
  signingKey,
})
createBackend(service).listen(port, () => {
  console.log(`Ripple backend on port ${port}`)
  console.log(`Public key to pin in the apps: ${rawPublicKey(signingKey).toString('hex')}`)
})
