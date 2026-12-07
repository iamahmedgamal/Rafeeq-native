#!/usr/bin/env node
// Vault crypto fixtures: encrypt with the web app's own WebCrypto code path, fixed IVs, so the Kotlin
// port can be compared byte for byte (and decrypt what the browser wrote).
// Run from the project root: node native/parity/vault/gen-fixtures.mjs
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '../../..')
const legacyRoot = process.env.RAFEEQ_LEGACY_ROOT ? path.resolve(process.env.RAFEEQ_LEGACY_ROOT) : path.join(repo, 'native/parity/legacy')
const cryptoMod = await import(pathToFileURL(path.join(legacyRoot, 'src/utils/vaultCrypto.js')).href)
const subtle = globalThis.crypto.subtle
const enc = new TextEncoder()
const dec = new TextDecoder()

const b64 = buf => Buffer.from(new Uint8Array(buf)).toString('base64')
const bytes = b64Text => Uint8Array.from(Buffer.from(b64Text, 'base64'))

async function keyFor(pin, saltB64, iterations) {
  const base = await subtle.importKey('raw', enc.encode(pin), 'PBKDF2', false, ['deriveKey'])
  return subtle.deriveKey({ name: 'PBKDF2', salt: bytes(saltB64), iterations, hash: 'SHA-256' }, base, { name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt'])
}
async function encryptFixed(key, ivB64, text) {
  const ct = await subtle.encrypt({ name: 'AES-GCM', iv: bytes(ivB64) }, key, enc.encode(text))
  return { iv: ivB64, ct: b64(ct) }
}

const salt = Buffer.from('0123456789abcdef', 'utf8').toString('base64')
const ivs = [
  Buffer.from('iv-0123456789ab'.slice(0, 12), 'utf8').toString('base64'),
  Buffer.from('ABCDEFGHIJKL', 'utf8').toString('base64')
]
const pins = ['482913', '0091', 'كلمة سر ٧٧']
const iterations = [1000, 1000, 310000]

const cases = []
for (let i = 0; i < pins.length; i++) {
  const pin = pins[i]
  const iter = iterations[i]
  const key = await keyFor(pin, salt, iter)
  const verifier = await encryptFixed(key, ivs[i % 2], JSON.stringify(cryptoMod.VERIFIER_TEXT))
  const doc = { cat: 'هوية', title: 'بطاقة الرقم القومي', expiry: '2030-05-01', images: ['data:image/png;base64,AAAA'], id: 'doc_1', createdAt: 1765000000000 }
  const secret = {}
  for (const f of ['cat', 'title', 'expiry', 'images', 'front', 'back']) if (doc[f] !== undefined) secret[f] = doc[f]
  const encBox = await encryptFixed(key, ivs[1 - i % 2], JSON.stringify(secret))
  cases.push({
    pin, salt, iterations: iter,
    verifierIv: verifier.iv, verifierCt: verifier.ct,
    docIv: encBox.iv, docCt: encBox.ct,
    docSecretJson: JSON.stringify(secret),
    docPlain: doc,
    sealed: { id: doc.id, createdAt: doc.createdAt, enc: encBox },
    legacyHash: await cryptoMod.legacyPinHash(pin)
  })
}

const lockouts = []
for (const fails of [0, 3, 4, 5, 6, 8, 12, 20]) {
  const lastFail = 1765000000000
  for (const nowMs of [lastFail, lastFail + 15000, lastFail + 45000, lastFail + 100000, lastFail + 7200000]) {
    lockouts.push({ fails, lastFailMs: lastFail, nowMs, expect: cryptoMod.lockoutRemainingMs({ fails, lastFail }, nowMs) })
  }
}

fs.mkdirSync(path.join(repo, 'app/src/test/resources/vault'), { recursive: true })
fs.writeFileSync(path.join(repo, 'app/src/test/resources/vault/js.json'), JSON.stringify({ cases, lockouts }, null, 1) + '\n')
console.log(`vault fixtures: ${cases.length} crypto cases, ${lockouts.length} lockout cases`)
