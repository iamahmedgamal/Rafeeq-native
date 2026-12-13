#!/usr/bin/env node
// Place discovery parity (Phase 1 item 21, 2.10.59).
//
// Source of truth: src/utils/placeDiscovery.js @ 2.10.59 (mirrored with its chain:
// catalogBrowse.js -> placeStatus.js -> placeHours.js -> digits.js, plus dataValidation.js).
// Item 21: no more «search the map» buttons — where a row carries coordinates the button
// opens the maps app straight at those coordinates, verified or not; no coordinates means
// no button (null), never a name search. placeMapUrl keeps its old search fallback only
// because the legacy tests pin it and NearestOffice still uses it.
// This script writes:
//   native/parity/places/out/js.json          expectations, id -> string
//   native/parity/places/generated/PlaceCases.kt   the same inputs as Kotlin literals
// There is no Kotlin port yet (app/ is being fetched separately): js.json is the baseline
// the future port must match. Run from the repo root:
//   RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/places/gen.mjs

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
const pd = await mod('src/utils/placeDiscovery.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}
const j = arr => arr.join(',')

// A verified pin: coordinatesVerified true + a real source URL + a verification date
// no older than 180 days. Everything else is unverified — Phase 1 stamped 0/605 offices
// and 0/954 schools verified, so every row ships with coordinatesVerified: false.
// Verification dates are relative to the run itself, so the expectations stay stable:
// a pin verified 10 days ago is fresh, one verified 200 days ago is stale, one dated
// 5 days in the future is not verified yet.
const NOW = Date.now()
const daysAgo = n => new Date(NOW - n * 86400000).toISOString().slice(0, 10)
const office = (over = {}) => ({
  name: 'مكتب بريد وسط البلد', address: 'شارع طلعت حرب', area: 'وسط البلد', gov: 'القاهرة',
  lat: 30.0444, lng: 31.2357, coordinatesVerified: false,
  coordinateSource: 'غير موثّق — يحتاج توثيق', ...over
})
const verifiedOffice = () => office({
  coordinatesVerified: true,
  coordinateSource: 'https://example.gov.eg/offices/1',
  coordinateSourceUrl: 'https://example.gov.eg/offices/1',
  coordinateVerifiedAt: daysAgo(10)
})

const places = [
  ['unverified-with-coords', office()],
  ['verified', verifiedOffice()],
  ['no-coords', office({ lat: undefined, lng: undefined })],
  ['coords-as-strings', office({ lat: '30.0444', lng: '31.2357' })],
  ['bad-lat', office({ lat: 999, lng: 31.2357 })],
  ['stale-verification', verifiedOffice()],
  ['no-source-url', office({ coordinatesVerified: true, coordinateSourceUrl: '', coordinateVerifiedAt: daysAgo(10) })],
  ['future-date', office({ coordinatesVerified: true, coordinateSourceUrl: 'https://example.gov.eg/x', coordinateVerifiedAt: daysAgo(-5) })]
]
places[5][1] = office({
  coordinatesVerified: true,
  coordinateSourceUrl: 'https://example.gov.eg/offices/1',
  coordinateVerifiedAt: daysAgo(200)
})

// ---------------------------------------------------------------- direct map links (item 21)
for (const [label, place] of places) {
  add('placeDirectMapUrl', [label], pd.placeDirectMapUrl(place))
  add('placeMapUrl', [label], pd.placeMapUrl(place))
  add('placePinVerified', [label], pd.placePinVerified(place, NOW))
  const st = pd.placeCoordinateStatus(place)
  add('placeCoordinateStatus', [label], `${st.verified}|${st.source}`)
}
// The unverified warning rides alongside the button: an unverified row WITH coordinates
// still gets a direct link — verification is not a reason to send the reader to search.
add('directLinkDespiteUnverified', ['unverified-with-coords'],
  pd.placeDirectMapUrl(office()) !== null && pd.placeDirectMapUrl(office()).includes('destination=30.0444,31.2357'))
// No coordinates: no button (null), never a name search.
add('directLinkNullWithoutCoords', ['no-coords'], pd.placeDirectMapUrl(office({ lat: undefined, lng: undefined })) === null)

// ---------------------------------------------------------------- nearest place
const list = [
  office({ name: 'بعيد', lat: 31.2, lng: 29.9 }),
  office({ name: 'قريب', lat: 30.05, lng: 31.24 }),
  office({ name: 'بلا إحداثيات', lat: undefined, lng: undefined })
]
const nearest = pd.nearestPlace(list, 30.0444, 31.2357)
add('nearestPlace', ['cairo-list'], nearest ? `${nearest.p.name}|${nearest.km.toFixed(2)}` : 'null')
add('nearestPlaceEmpty', ['empty'], pd.nearestPlace([], 30.0444, 31.2357))
add('nearestPlaceNoCoords', ['no-coords-only'], pd.nearestPlace([office({ lat: undefined, lng: undefined })], 30.0444, 31.2357))

// ---------------------------------------------------------------- offices toggle label
for (const [shown, total] of [[11, 605], [605, 605], [0, 605], [3, 3]]) {
  add('officesToggleLabel', [shown, total], pd.officesToggleLabel(shown, total))
}

// ---------------------------------------------------------------- write outputs
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const ktLines = []
ktLines.push('// GENERATED by native/parity/places/gen.mjs - do not edit by hand.')
ktLines.push('package parity.places')
ktLines.push('')
ktLines.push('object PlaceCases {')
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  ktLines.push(`    val ${fam} = listOf(`)
  for (const r of rows) ktLines.push(`        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  ktLines.push('    )')
}
ktLines.push('}')
fs.writeFileSync(path.join(genDir, 'PlaceCases.kt'), ktLines.join('\n') + '\n')
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js, null, 0) + '\n')
const familiesSummary = families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')
fs.writeFileSync(path.join(outDir, 'families.txt'), familiesSummary + '\n')
console.log(`wrote ${Object.keys(js).length} cases: ${familiesSummary}`)
