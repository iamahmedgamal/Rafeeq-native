#!/usr/bin/env node
// Staged service flow parity (Phase 1 item 19, 2.10.59).
//
// Source of truth: src/data/variants.js @ 2.10.59 — SERVICE_CASE_FLOWS pins the
// case -> type -> checklist contract on top of the VARIANTS rows (which the tests pin
// verbatim, so the flow contract lives in its own export and only references variant ids).
// This script checks the contract in node and writes:
//   native/parity/services/out/js.json          expectations, id -> string
//   native/parity/services/generated/ServiceCases.kt   the same inputs as Kotlin literals
// There is no Kotlin port yet (app/ is being fetched separately): js.json is the baseline
// the future port must match. Run from the repo root:
//   RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/services/gen.mjs

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '../../..')
const legacyRoot = process.env.RAFEEQ_LEGACY_ROOT ? path.resolve(process.env.RAFEEQ_LEGACY_ROOT) : repo
const outDir = path.join(here, 'out')
const genDir = path.join(here, 'generated')
fs.mkdirSync(outDir, { recursive: true })
fs.mkdirSync(genDir, { recursive: true })

const mod = rel => import(pathToFileURL(path.join(legacyRoot, rel)).href)
const { VARIANTS, VARIANTS_NOTE, SERVICE_CASE_FLOWS } = await mod('src/data/variants.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}
const j = arr => arr.join(',')

// ---------------------------------------------------------------- flow shape
// Every staged service walks case -> type -> checklist, in that order, and nothing
// (type picker, docs, steps, fee estimate) appears before a case is picked.
for (const [service, flow] of Object.entries(SERVICE_CASE_FLOWS)) {
  add('flowSteps', [service], j(flow.steps))
  add('flowStepCount', [service], flow.steps.length)
  add('flowCaseIds', [service], j(flow.cases.map(c => c.id)))
  for (const c of flow.cases) {
    // A case points at a real variant id, or at null + a notice (the under-15 case only).
    const resolves = c.variantId === null
      ? (typeof c.notice === 'string' && c.notice.length > 0 && c.hideType === true && c.hideDocs === true)
      : (VARIANTS[service] || []).some(v => v.id === c.variantId)
    add('caseResolves', [service, c.id], resolves)
    add('caseVariant', [service, c.id], c.variantId === null ? 'null+notice' : c.variantId)
  }
}

// ---------------------------------------------------------------- age threshold 15 (Phase 1 item 19)
// The national-ID first-issue case splits at 15: under 15 is notice-only (no card is
// issued, the birth certificate is the document); 15+ is a real variant. The passport
// splits the same way (adult «15 سنة وأكتر», child «أقل من 15 سنة»).
const under15 = SERVICE_CASE_FLOWS['id-card'].cases.find(c => c.id === 'first-under-15')
add('under15NoticeOnly', ['id-card'], `${under15.variantId === null}|${under15.hideType === true}|${under15.hideDocs === true}|${under15.notice}`)
add('under15NoticeMentions15', ['id-card'], under15.notice.includes('15'))
const first15plus = SERVICE_CASE_FLOWS['id-card'].cases.find(c => c.id === 'first-15-plus')
add('first15plusVariant', ['id-card'], first15plus.variantId)
const idFirst = VARIANTS['id-card'][0]
add('idCardFirstRow', ['id-card'], `${idFirst.id}|${JSON.stringify(idFirst.docs)}|${idFirst.note.includes('15 سنة')}`)
const passportCases = SERVICE_CASE_FLOWS['passport'].cases
add('passportCaseIds', ['passport'], j(passportCases.map(c => c.id)))
// Lost and damaged stay ONE case: the sources list them together, and damaged-only papers
// are not verified on their own — splitting them would invent a damaged checklist.
add('passportLostIsSingleCase', ['passport'], passportCases.filter(c => c.id === 'lost').length)
for (const vid of ['adult', 'child', 'renew', 'lost']) {
  const v = (VARIANTS['passport'] || []).find(x => x.id === vid)
  add('passportVariantExists', ['passport', vid], !!v)
}
const passportChild = (VARIANTS['passport'] || []).find(x => x.id === 'child')
add('passportChildNote', ['passport'], passportChild ? String(passportChild.note || passportChild.name || '') : 'missing')
const renewCases = SERVICE_CASE_FLOWS['passport-renew'].cases
add('passportRenewCaseIds', ['passport-renew'], j(renewCases.map(c => c.id)))
for (const vid of ['expiry', 'pages', 'data']) {
  add('passportRenewVariantExists', ['passport-renew', vid], (VARIANTS['passport-renew'] || []).some(x => x.id === vid))
}

// ---------------------------------------------------------------- no invented 16
// The only «16» left in variants.js is the criminal-record variant (its own source says 16).
// No passport / national-ID note may still say 16.
const idCardNotes = (VARIANTS['id-card'] || []).map(v => v.note || '').join(' ')
const passportNotes = (VARIANTS['passport'] || []).map(v => v.note || '').join(' ')
add('no16InIdCardNotes', ['id-card'], !/16/.test(idCardNotes))
add('no16InPassportNotes', ['passport'], !/16/.test(passportNotes))
add('variantsNote', [], VARIANTS_NOTE)

// ---------------------------------------------------------------- write outputs
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const ktLines = []
ktLines.push('// GENERATED by native/parity/services/gen.mjs - do not edit by hand.')
ktLines.push('package parity.services')
ktLines.push('')
ktLines.push('object ServiceCases {')
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  ktLines.push(`    val ${fam} = listOf(`)
  for (const r of rows) ktLines.push(`        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  ktLines.push('    )')
}
ktLines.push('}')
fs.writeFileSync(path.join(genDir, 'ServiceCases.kt'), ktLines.join('\n') + '\n')
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js, null, 0) + '\n')
const familiesSummary = families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')
fs.writeFileSync(path.join(outDir, 'families.txt'), familiesSummary + '\n')
console.log(`wrote ${Object.keys(js).length} cases: ${familiesSummary}`)
