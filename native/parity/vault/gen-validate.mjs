#!/usr/bin/env node
// Backup-validation fixtures: the web app's own validateVaultBackup decides each case, and the Kotlin
// port must reach the same verdict with the same wording.
// Run from the project root: node native/parity/vault/gen-validate.mjs
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '../../..')
const legacyRoot = process.env.RAFEEQ_LEGACY_ROOT ? path.resolve(process.env.RAFEEQ_LEGACY_ROOT) : path.join(repo, 'native/parity/legacy')

try { Object.defineProperty(globalThis, 'navigator', { value: { locks: { request: async (name, fn) => fn() } }, configurable: true }) } catch { /* node 22 exposes navigator as get-only; validateVaultBackup does not need it */ }
globalThis.localStorage = { store: {}, getItem(k) { return this.store[k] ?? null }, setItem(k, v) { this.store[k] = String(v) }, removeItem(k) { delete this.store[k] } }
globalThis.indexedDB = { open() { throw new Error('not used in validation fixtures') }, deleteDatabase() { return {} } }

const restore = await import(pathToFileURL(path.join(legacyRoot, 'src/utils/vaultRestore.js')).href)
const cryptoMod = await import(pathToFileURL(path.join(legacyRoot, 'src/utils/vaultCrypto.js')).href)

const policy = { freeDocuments: 1, proDocuments: 40, documentMiB: 6, vaultMiB: 150 }
const pin = '482913'
const salt = Buffer.from('0123456789abcdef', 'utf8').toString('base64')
const { key, meta } = await cryptoMod.createVaultMeta(pin, 1000)

const plainDoc = (id = 'doc_1') => ({ id, createdAt: 1765000000000, cat: 'هوية', title: 'بطاقة', expiry: '2030-05-01', images: ['data:image/png;base64,AAAA'] })
const sealed = await cryptoMod.sealDoc(key, plainDoc('doc_2'))

const cases = [
  { name: 'plain single doc, free plan', backup: { v: 2, meta: null, docs: [plainDoc()] }, pin: '', isPro: false, fileBytes: 1000 },
  { name: 'two docs on free plan', backup: { v: 2, docs: [plainDoc('a'), plainDoc('b')] }, pin: '', isPro: false, fileBytes: 1000 },
  { name: 'two docs on pro plan', backup: { v: 2, docs: [plainDoc('a'), plainDoc('b')] }, pin: '', isPro: true, fileBytes: 1000 },
  { name: 'file over the plan size', backup: { v: 2, docs: [plainDoc()] }, pin: '', isPro: false, fileBytes: 151 * 1048576 },
  { name: 'unknown version', backup: { v: 3, docs: [plainDoc()] }, pin: '', isPro: false, fileBytes: 1000 },
  { name: 'missing docs array', backup: { v: 2 }, pin: '', isPro: false, fileBytes: 1000 },
  { name: 'locked backup, right pin', backup: { v: 2, meta, docs: [sealed] }, pin, isPro: true, fileBytes: 2000 },
  { name: 'locked backup, wrong pin', backup: { v: 2, meta, docs: [sealed] }, pin: '000000', isPro: true, fileBytes: 2000 },
  { name: 'sealed doc without a lock', backup: { v: 2, docs: [sealed] }, pin: '', isPro: true, fileBytes: 2000 },
  { name: 'duplicate ids', backup: { v: 2, docs: [plainDoc('dup'), plainDoc('dup')] }, pin: '', isPro: true, fileBytes: 2000 },
  { name: 'doc with a bad image field', backup: { v: 2, docs: [{ id: 'x', createdAt: 1, front: 'not-an-image' }] }, pin: '', isPro: true, fileBytes: 2000 },
  { name: 'doc without createdAt', backup: { v: 2, docs: [{ id: 'y', cat: 'هوية' }] }, pin: '', isPro: true, fileBytes: 2000 },
  { name: 'lock with a broken salt', backup: { v: 2, meta: { ...meta, salt: 'short' }, docs: [sealed] }, pin, isPro: true, fileBytes: 2000 },
  { name: 'lock with an out-of-range iteration count', backup: { v: 2, meta: { ...meta, iterations: 10 }, docs: [sealed] }, pin, isPro: true, fileBytes: 2000 },
  { name: 'empty backup', backup: { v: 2, docs: [] }, pin: '', isPro: false, fileBytes: 100 }
]

const out = []
for (const c of cases) {
  let verdict
  try {
    const result = await restore.validateVaultBackup(c.backup, { policy, isPro: c.isPro, fileBytes: c.fileBytes, pin: c.pin })
    verdict = { ok: true, ids: result.docs.map(d => d.id).sort(), hasKey: Boolean(result.key) }
  } catch (e) {
    verdict = { ok: false, error: e.message }
  }
  out.push({ name: c.name, backup: c.backup, pin: c.pin, isPro: c.isPro, fileBytes: c.fileBytes, expect: verdict })
}

fs.writeFileSync(path.join(repo, 'app/src/test/resources/vault/validate.json'), JSON.stringify({ policy, cases: out }, null, 1) + '\n')
console.log(`vault validation fixtures: ${out.length} cases (${out.filter(c => c.expect.ok).length} accepted)`)
