#!/usr/bin/env node
// Daily-card deck parity (Phase 1 item 10, 2.10.59).
//
// Source of truth: src/data/dailyCardDeck.js @ 2.10.59 — the deck is devotional only:
// 40 dua + 50 advice + 24 ayah = 114 cards, 0 fee/doc cards, an ayah every 5th card.
// (The old deck was generated from service data — fee rows and paper checklists — so a
// daily card could show government paperwork. That generation is gone entirely.)
// NOTE (2026-12-10 duas audit, «تدقيق الأدعية والأذكار في رفيق» §6): the 40 dua texts
// were audited — 2 incomplete texts completed (§3), 6 weak/munkar replaced with the audit's
// alternatives (§4, same ids), dua-hamm-hazan unified on the Bukhari 6369 text — and every
// dua source is now book + number + sunnah.com link (§2). This harness pins the deck
// exactly as it ships; it does not bless the wording.
// This script writes:
//   native/parity/daily-cards/out/js.json          expectations, id -> string
//   native/parity/daily-cards/generated/DailyCardCases.kt   the same inputs as Kotlin literals
// There is no Kotlin port yet (app/ is being fetched separately): js.json is the baseline
// the future port must match. Run from the repo root:
//   RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/daily-cards/gen.mjs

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
const { DAILY_CARD_DECK } = await mod('src/data/dailyCardDeck.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}
const j = arr => arr.join(',')

// ---------------------------------------------------------------- deck composition
const byKind = k => DAILY_CARD_DECK.filter(c => c.kind === k)
add('deckTotal', [], DAILY_CARD_DECK.length)
add('deckDua', [], byKind('dua').length)
add('deckAdvice', [], byKind('advice').length)
add('deckAyah', [], byKind('devotional').length)
add('deckFeeOrDoc', [], DAILY_CARD_DECK.filter(c => ['fee', 'doc', 'document', 'service', 'papers'].includes(c.kind)).length)
add('deckKinds', [], j([...new Set(DAILY_CARD_DECK.map(c => c.kind))].sort()))
add('deckUniqueIds', [], new Set(DAILY_CARD_DECK.map(c => c.id)).size)
add('deckUniqueTitles', [], new Set(DAILY_CARD_DECK.map(c => c.title)).size)
add('deckAllHaveBody', [], DAILY_CARD_DECK.every(c => typeof c.body === 'string' && c.body.length > 0))
add('deckAllHaveSource', [], DAILY_CARD_DECK.every(c => typeof c.source === 'string' && c.source.length > 0))
// Dua cards carry book + number + sunnah.com link (audit 2026-12-10 §2); advice cards
// still point at their public page on the Rafeeq site; ayah cards at quran.com.
add('duaSourcesHaveSunnahLink', [], byKind('dua').every(c => c.source.includes('https://sunnah.com/')))
add('adviceSourcesOnSite', [], byKind('advice').every(c => c.source.startsWith('https://rafeeq-eg.pages.dev/?card=advice-')))
add('ayahSourcesOnQuranCom', [], byKind('devotional').every(c => c.source.startsWith('https://quran.com/')))
// No card shows a source line inside the card image itself (item 12): the deck carries the
// source as data for the Sources page, and the rendered card footer is brand-only.
add('deckAttributionHasNoInlineSource', [], DAILY_CARD_DECK.every(c => !/المصدر:/.test(c.attribution || '')))

// ---------------------------------------------------------------- rotation: an ayah every 5th card
// The deck interleaves one ayah after every 5 devotional-pool cards (90 pool cards -> 18
// interleaved ayahs), then appends the remaining 6 ayahs at the end: 90 + 24 = 114.
const ayahPositions = DAILY_CARD_DECK.map((c, i) => (c.kind === 'devotional' ? i : -1)).filter(i => i >= 0)
add('ayahPositions', [], j(ayahPositions))
for (const i of [0, 1, 2, 3, 4, 5, 10, 11, 16, 17, 107, 108, 113]) {
  add('deckCardAt', [i], `${DAILY_CARD_DECK[i].kind}|${DAILY_CARD_DECK[i].id}`)
}
add('ayahEveryFifthInterleaved', [], ayahPositions.slice(0, 18).every((pos, n) => pos === 5 + n * 6))
add('ayahTailAppended', [], ayahPositions.slice(18).every((pos, n) => pos === 108 + n))
// The devotional pool is capped at 90 (dua + advice), the 24 ayahs sit outside the cap.
add('devotionalPoolCap', [], byKind('dua').length + byKind('advice').length)
add('ayahShare', [], (byKind('devotional').length / DAILY_CARD_DECK.length).toFixed(3))

// ---------------------------------------------------------------- palettes cycle nile / sand / sea / night
const palettes = ['nile', 'sand', 'sea', 'night']
add('paletteCycle', [], DAILY_CARD_DECK.every((c, i) => c.palette === palettes[i % 4]))
for (const i of [0, 1, 2, 3, 4]) add('deckPaletteAt', [i], DAILY_CARD_DECK[i].palette)
// The home tile takes the title as-is (max 24 chars, no ellipsis cut — item 10/11).
add('tileIsTitle', [], DAILY_CARD_DECK.every(c => c.tile === c.title))
add('titleMaxChars', [], Math.max(...DAILY_CARD_DECK.map(c => c.title.length)))

// ---------------------------------------------------------------- write outputs
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const ktLines = []
ktLines.push('// GENERATED by native/parity/daily-cards/gen.mjs - do not edit by hand.')
ktLines.push('package parity.dailycards')
ktLines.push('')
ktLines.push('object DailyCardCases {')
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  ktLines.push(`    val ${fam} = listOf(`)
  for (const r of rows) ktLines.push(`        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  ktLines.push('    )')
}
ktLines.push('}')
fs.writeFileSync(path.join(genDir, 'DailyCardCases.kt'), ktLines.join('\n') + '\n')
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js, null, 0) + '\n')
const familiesSummary = families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')
fs.writeFileSync(path.join(outDir, 'families.txt'), familiesSummary + '\n')
console.log(`wrote ${Object.keys(js).length} cases: ${familiesSummary}`)
