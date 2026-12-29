import assert from 'node:assert/strict'
import { createHmac, diffieHellman, generateKeyPairSync, sign } from 'node:crypto'
import { after, beforeEach, test } from 'node:test'
import { publicKeyFromRaw, rawPublicKey, readCertificate } from '../src/certificate.js'
import { EnrollmentService } from '../src/enrollment.js'
import { GoogleVerifier } from '../src/google.js'
import { createBackend } from '../src/server.js'
import { Store } from '../src/store.js'

const DAY = 24 * 60 * 60 * 1000
const CLIENT_ID = 'test-client'
const google = generateKeyPairSync('rsa', { modulusLength: 2048 })
const signing = generateKeyPairSync('ed25519')

let now, googleDown, server, store, base

const part = (value) => Buffer.from(JSON.stringify(value)).toString('base64url')

function idToken(claims = {}, { header = {}, key = google.privateKey } = {}) {
  const content = `${part({ alg: 'RS256', kid: 'k1', ...header })}.${part({
    iss: 'https://accounts.google.com', aud: CLIENT_ID, sub: 'google-1', exp: now / 1000 + 3600, ...claims,
  })}`
  return `${content}.${sign('RSA-SHA256', Buffer.from(content), key).toString('base64url')}`
}

/** A phone with its two key pairs. */
function phone() {
  const ed = generateKeyPairSync('ed25519')
  const dh = generateKeyPairSync('x25519')
  const edRaw = rawPublicKey(ed.publicKey)
  const dhRaw = rawPublicKey(dh.publicKey)
  return {
    keys: { ed25519: edRaw.toString('hex'), x25519: dhRaw.toString('hex') },
    prove({ challenge, serverPublicKey }, { signKey = ed.privateKey, dhKey = dh.privateKey } = {}) {
      const transcript = Buffer.concat([Buffer.from(challenge, 'hex'), edRaw, dhRaw])
      const secret = diffieHellman({
        privateKey: dhKey,
        publicKey: publicKeyFromRaw('X25519', Buffer.from(serverPublicKey, 'hex')),
      })
      return Buffer.concat([
        sign(null, transcript, signKey), createHmac('sha256', secret).update(transcript).digest(),
      ]).toString('hex')
    },
  }
}

async function post(path, body) {
  const response = await fetch(base + path, {
    method: 'POST', body: typeof body === 'string' ? body : JSON.stringify(body),
  })
  return { status: response.status, body: await response.json() }
}

const start = (device, token = idToken()) => post('/v1/enrollments', { idToken: token, ...device.keys })
const finish = (id, proof) => post(`/v1/challenges/${id}`, { proof })

async function enroll(device, token) {
  const { body } = await start(device, token)
  return finish(body.id, device.prove(body))
}

beforeEach(async () => {
  now = Date.UTC(2027, 0, 1)
  googleDown = false
  store = new Store(':memory:')
  const verifier = new GoogleVerifier({
    clientId: CLIENT_ID,
    now: () => now,
    fetchKeys: async () => {
      if (googleDown) throw new Error('offline')
      return [{ ...google.publicKey.export({ format: 'jwk' }), kid: 'k1' }]
    },
  })
  server?.close()
  server = createBackend(new EnrollmentService({
    store, google: verifier, signingKey: signing.privateKey, now: () => now,
  }))
  await new Promise((resolve) => server.listen(0, '127.0.0.1', resolve))
  base = `http://127.0.0.1:${server.address().port}`
})
after(() => {
  server.close()
  server.closeAllConnections()
})

test('enrolling returns a certificate that phones can check offline', async () => {
  const device = phone()
  const { status, body } = await enroll(device)
  assert.equal(status, 200)
  assert.equal(body.expiresAt, now + 30 * DAY)
  const certificate = readCertificate(Buffer.from(body.certificate, 'hex'), signing.publicKey)
  assert.equal(certificate.userId, body.userId)
  assert.equal(certificate.ed25519.toString('hex'), device.keys.ed25519)
  assert.equal(certificate.x25519.toString('hex'), device.keys.x25519)
  assert.equal(certificate.issuedAt, now)
  assert.equal(certificate.expiresAt, body.expiresAt)
})

test('a changed certificate is not genuine', async () => {
  const { body } = await enroll(phone())
  const bytes = Buffer.from(body.certificate, 'hex')
  bytes[20] ^= 1
  assert.equal(readCertificate(bytes, signing.publicKey), null)
})

test('a new phone keeps the user ID, another account gets its own', async () => {
  const first = (await enroll(phone())).body.userId
  assert.equal((await enroll(phone())).body.userId, first)
  assert.notEqual((await enroll(phone(), idToken({ sub: 'google-2' }))).body.userId, first)
  assert.ok(!first.includes('google'))
})

test('bad google tokens are refused', async () => {
  const stranger = generateKeyPairSync('rsa', { modulusLength: 2048 })
  const [head, , signature] = idToken().split('.')
  const bad = {
    'other app': idToken({ aud: 'other' }),
    'other issuer': idToken({ iss: 'https://evil.example' }),
    expired: idToken({ exp: now / 1000 - 120 }),
    'no account': idToken({ sub: '' }),
    'wrong key': idToken({}, { key: stranger.privateKey }),
    'unknown key': idToken({}, { header: { kid: 'k2' } }),
    'no algorithm': idToken({}, { header: { alg: 'none' } }),
    'changed content': `${head}.${part({ iss: 'accounts.google.com', aud: CLIENT_ID, sub: 'x', exp: 9e9 })}.${signature}`,
    rubbish: 'rubbish',
    'null parts': `${part(null)}.${part(null)}.x`,
  }
  for (const [name, token] of Object.entries(bad)) {
    assert.equal((await start(phone(), token)).status, 401, name)
  }
})

test('google being down is not the user\'s fault', async () => {
  googleDown = true
  assert.equal((await start(phone())).status, 503)
})

test('both private keys must be proven', async () => {
  const device = phone()
  for (const wrong of [
    { signKey: generateKeyPairSync('ed25519').privateKey },
    { dhKey: generateKeyPairSync('x25519').privateKey },
  ]) {
    const { body } = await start(device)
    assert.equal((await finish(body.id, device.prove(body, wrong))).status, 403)
  }
})

test('an unusable x25519 key is refused', async () => {
  const device = phone()
  device.keys.x25519 = '00'.repeat(32)
  const { body } = await start(device)
  assert.equal((await finish(body.id, device.prove(body))).status, 403)
})

test('a challenge works once and for five minutes', async () => {
  const device = phone()
  const first = (await start(device)).body
  assert.equal((await finish(first.id, '00'.repeat(96))).status, 403)
  assert.equal((await finish(first.id, device.prove(first))).status, 410)
  const second = (await start(device)).body
  now += 5 * 60 * 1000 + 1
  assert.equal((await finish(second.id, device.prove(second))).status, 410)
})

test('a proof cannot be used for another challenge', async () => {
  const device = phone()
  const first = (await start(device)).body
  const second = (await start(device)).body
  assert.equal((await finish(second.id, device.prove(first))).status, 403)
})

test('renewal needs no google token and keeps the user', async () => {
  const device = phone()
  const { userId } = (await enroll(device)).body
  now += 25 * DAY
  const { status, body } = await post('/v1/renewals', device.keys)
  assert.equal(status, 200)
  const renewed = (await finish(body.id, device.prove(body))).body
  assert.equal(renewed.userId, userId)
  assert.equal(renewed.expiresAt, now + 30 * DAY)
})

test('only an enrolled pair of keys can renew', async () => {
  const device = phone()
  assert.equal((await post('/v1/renewals', device.keys)).status, 403)
  await enroll(device)
  assert.equal((await post('/v1/renewals', { ...device.keys, x25519: phone().keys.x25519 })).status, 403)
})

test('bad requests are refused', async () => {
  assert.equal((await post('/v1/enrollments', 'not json')).status, 400)
  assert.equal((await post('/v1/enrollments', 'null')).status, 400)
  assert.equal((await post('/v1/enrollments', { idToken: idToken(), ed25519: 'zz', x25519: '' })).status, 400)
  assert.equal((await post('/v1/enrollments', { ...phone().keys })).status, 400)
  assert.equal((await post('/v1/renewals', 'x'.repeat(20_000))).status, 413)
  assert.equal((await post('/nothing', {})).status, 404)
  assert.equal((await fetch(`${base}/health`)).status, 200)
})
