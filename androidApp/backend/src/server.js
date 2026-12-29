import { createServer } from 'node:http'
import { RequestError } from './enrollment.js'
import { PROOF_BYTES } from './proof.js'

const MAX_BODY_BYTES = 16 * 1024

async function readJson(request) {
  const chunks = []
  let size = 0
  for await (const chunk of request) {
    size += chunk.length
    if (size > MAX_BODY_BYTES) throw new RequestError(413, 'too_large')
    chunks.push(chunk)
  }
  try {
    const body = JSON.parse(Buffer.concat(chunks).toString('utf8'))
    if (body !== null && typeof body === 'object') return body
  } catch {
    // Handled below.
  }
  throw new RequestError(400, 'invalid_json')
}

function hexField(body, name, bytes) {
  const value = body[name]
  if (typeof value !== 'string' || value.length !== bytes * 2 || !/^[0-9a-f]*$/.test(value)) {
    throw new RequestError(400, `invalid_${name}`)
  }
  return Buffer.from(value, 'hex')
}

const keysFrom = (body) => ({ ed25519: hexField(body, 'ed25519', 32), x25519: hexField(body, 'x25519', 32) })

/** Buffers become hex, everything else is sent as it is. */
const toWire = (result) => Object.fromEntries(
  Object.entries(result).map(([key, value]) => [key, Buffer.isBuffer(value) ? value.toString('hex') : value]),
)

async function route(service, request) {
  const { pathname } = new URL(request.url, 'http://localhost')
  if (request.method === 'GET' && pathname === '/health') return { status: 'ok' }
  if (request.method !== 'POST') throw new RequestError(404, 'not_found')

  if (pathname === '/v1/enrollments') {
    const body = await readJson(request)
    if (typeof body.idToken !== 'string') throw new RequestError(400, 'invalid_idToken')
    return service.start({ idToken: body.idToken, ...keysFrom(body) })
  }
  if (pathname === '/v1/renewals') return service.startRenewal(keysFrom(await readJson(request)))

  const finish = pathname.match(/^\/v1\/challenges\/([0-9a-f]{32})$/)
  if (finish) return service.finish(finish[1], hexField(await readJson(request), 'proof', PROOF_BYTES))
  throw new RequestError(404, 'not_found')
}

export function createBackend(service) {
  const server = createServer(async (request, response) => {
    let status = 200
    let body
    try {
      body = toWire(await route(service, request))
    } catch (error) {
      const refused = error instanceof RequestError
      status = refused ? error.status : 500
      body = { error: refused ? error.code : 'internal' }
      if (!refused) console.error(error)
    }
    const headers = { 'content-type': 'application/json', 'cache-control': 'no-store' }
    // The rest of an oversized body is never read, so this connection cannot be reused.
    if (status === 413) headers.connection = 'close'
    response.writeHead(status, headers).end(JSON.stringify(body))
  })
  server.requestTimeout = 15_000
  return server
}
