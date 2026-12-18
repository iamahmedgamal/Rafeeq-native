#!/usr/bin/env node
// Adhan / notification-prefs parity (Phase 1, 2.10.59 — Ahmed's explicit adhan request).
//
// Source of truth: the pure subset mirror native/parity/legacy/src/utils/notificationPrefs.js
// (MUEZZINS, adhanSoundFor / adhanChannelFor, DEFAULT_NOTIF_PREFS, getNotifPrefs,
// sanitizeAdvicePolicy, pickAdviceTemplates, isWithinQuietHours). The Capacitor scheduling,
// previews and permission flows are device-only and are NOT mirrored (see the mirror header).
// This script writes:
//   native/parity/notifications/out/js.json          expectations, id -> string
//   native/parity/notifications/generated/AdhanCases.kt   the same inputs as Kotlin literals
// There is no Kotlin port yet (app/ is being fetched separately): js.json is the baseline
// the future port must match. Run from the repo root:
//   RAFEEQ_LEGACY_ROOT=native/parity/legacy TZ=Africa/Cairo node native/parity/notifications/gen.mjs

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

// The mirror reads localStorage for the stored prefs. A plain Map standing in for it keeps
// the same code paths without a browser.
class MemStorage {
  constructor() { this.m = new Map() }
  getItem(k) { return this.m.has(k) ? this.m.get(k) : null }
  setItem(k, v) { this.m.set(k, String(v)) }
  removeItem(k) { this.m.delete(k) }
  clear() { this.m.clear() }
}
globalThis.localStorage = new MemStorage()

const mod = rel => import(pathToFileURL(path.join(legacyRoot, rel)).href)
const np = await mod('src/utils/notificationPrefs.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}
const j = arr => arr.join(',')
const soundSig = s => s ? `${s.id}|${s.sound === undefined ? 'undefined' : s.sound}|${s.systemTone}` : 'null'
const chanSig = c => c ? `${c.id}|${c.sound === undefined ? 'undefined' : c.sound}` : 'null'

// ---------------------------------------------------------------- muezzins (3, not empty)
add('muezzinCount', [], np.MUEZZINS.length)
add('muezzinIds', [], j(np.MUEZZINS.map(m => m.id)))
for (const m of np.MUEZZINS) {
  add('muezzinRow', [m.id], `${m.name}|${m.kind}|${m.file}|${m.durationSec}|${m.fajrOnly === true}`)
}
add('duaAfterAdhan', [], `${np.DUA_AFTER_ADHAN.id}|${np.DUA_AFTER_ADHAN.durationSec}|${np.duaAfterAdhanUrl()}`)
add('findMuezzinKnown', ['ahmed_al_imadi'], np.findMuezzin('ahmed_al_imadi')?.id || 'null')
add('findMuezzinUnknown', ['nope'], np.findMuezzin('nope'))

// ---------------------------------------------------------------- adhanSoundFor: the default is the phone's system tone.
// A full adhan sounds only when the person picked one. Afasy Fajr sounds at Fajr only;
// every other prayer falls back to the default tone. 'silent' never sounds.
const prayers = ['Fajr', 'Dhuhr', 'Asr', 'Maghrib', 'Isha']
for (const muezzinId of ['default', 'ahmed_al_imadi', 'mishary_afasy_fajr', 'salawat_reminder', 'unknown-id', 'cairo_abdulbasit']) {
  for (const prayerKey of prayers) {
    add('adhanSoundFor', [muezzinId, 'voice', prayerKey], soundSig(np.adhanSoundFor(muezzinId, 'voice', prayerKey)))
  }
}
for (const muezzinId of ['default', 'ahmed_al_imadi']) {
  add('adhanSoundForSilent', [muezzinId], soundSig(np.adhanSoundFor(muezzinId, 'silent', 'Fajr')))
}
// The old code ignored the muezzin id entirely and always returned the prayer-voice
// channel: a picked muezzin must NOT resolve to the per-prayer voice file.
for (const prayerKey of prayers) {
  const s = np.adhanSoundFor('ahmed_al_imadi', 'voice', prayerKey)
  add('adhanSoundNotPrayerVoice', ['ahmed_al_imadi', prayerKey], s.id !== `rafeeq_prayer_voice_${prayerKey.toLowerCase()}_v7`)
}

// ---------------------------------------------------------------- adhanChannelFor / appToneChannelFor
for (const vib of [true, false]) {
  add('adhanChannelFor', ['ahmed_al_imadi', 'voice', 'Fajr', vib], chanSig(np.adhanChannelFor('ahmed_al_imadi', 'voice', 'Fajr', vib)))
  add('adhanChannelFor', ['default', 'voice', 'Fajr', vib], chanSig(np.adhanChannelFor('default', 'voice', 'Fajr', vib)))
  add('adhanChannelFor', ['ahmed_al_imadi', 'silent', 'Fajr', vib], chanSig(np.adhanChannelFor('ahmed_al_imadi', 'silent', 'Fajr', vib)))
  add('appToneChannelFor', ['default', vib], chanSig(np.appToneChannelFor('default', vib)))
}

// ---------------------------------------------------------------- defaults + getNotifPrefs
add('defaultMuezzin', [], np.DEFAULT_NOTIF_PREFS.muezzin)
add('defaultDuaAfterAdhan', [], np.DEFAULT_NOTIF_PREFS.duaAfterAdhan)
add('defaultAdhanStyle', [], np.DEFAULT_NOTIF_PREFS.adhanStyle)
add('defaultQuietHours', [], `${np.DEFAULT_NOTIF_PREFS.quietHours.from}|${np.DEFAULT_NOTIF_PREFS.quietHours.to}`)
const prefSeeds = [
  {},
  { 'rfq_notif_prefs': JSON.stringify({ muezzin: 'ahmed_al_imadi' }) },
  { 'rfq_notif_prefs': JSON.stringify({ muezzin: 'cairo_abdulbasit' }) },
  { 'rfq_notif_prefs': JSON.stringify({ muezzin: 'mishary_afasy_fajr', duaAfterAdhan: true }) },
  { 'rfq_notif_prefs': JSON.stringify({ muezzin: 'unknown-voice' }) },
  { 'rfq_notif_prefs': 'not json' }
]
for (const seed of prefSeeds) {
  globalThis.localStorage = new MemStorage()
  for (const [k, v] of Object.entries(seed)) globalThis.localStorage.setItem(k, v)
  const p = np.getNotifPrefs()
  add('getNotifPrefs', [JSON.stringify(seed)], `${p.muezzin}|${p.adhanStyle}|${p.duaAfterAdhan}|${p.appTone}`)
}

// ---------------------------------------------------------------- advice policy + quiet hours
for (const raw of [{}, { maxPerDay: 5 }, { maxPerDay: 99 }, { maxPerDay: -1 }, { quiet: { from: '22:00', to: '07:00' } }, { quiet: { from: 'xx', to: 'yy' } }, { categoryDefaults: { smartAdhkar: 'sound', smartGeneral: 'bogus' } }]) {
  const s = np.sanitizeAdvicePolicy(raw)
  add('sanitizeAdvicePolicy', [JSON.stringify(raw)], `${s.enabled}|${s.maxPerDay}|${s.quiet.from}|${s.quiet.to}|${s.categoryDefaults.smartAdhkar}|${s.categoryDefaults.smartGeneral}`)
}
const qh = { enabled: true, from: '23:00', to: '06:30' }
for (const [h, m] of [[22, 59], [23, 0], [0, 30], [6, 29], [6, 30], [12, 0]]) {
  add('isWithinQuietHours', [h, m, '23:00-06:30'], np.isWithinQuietHours(h, m, qh))
}
add('isWithinQuietHoursDisabled', [23, 0], np.isWithinQuietHours(23, 0, { enabled: false, from: '23:00', to: '06:30' }))
add('adviceMaxPerDay', [], np.MAX_ADVICE_PER_DAY)
add('adHanStyles', [], j(np.ADHAN_STYLES.map(s => s.id)))

// ---------------------------------------------------------------- write outputs
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const ktLines = []
ktLines.push('// GENERATED by native/parity/notifications/gen.mjs - do not edit by hand.')
ktLines.push('package parity.notifications')
ktLines.push('')
ktLines.push('object AdhanCases {')
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  ktLines.push(`    val ${fam} = listOf(`)
  for (const r of rows) ktLines.push(`        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  ktLines.push('    )')
}
ktLines.push('}')
fs.writeFileSync(path.join(genDir, 'AdhanCases.kt'), ktLines.join('\n') + '\n')
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js, null, 0) + '\n')
const familiesSummary = families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')
fs.writeFileSync(path.join(outDir, 'families.txt'), familiesSummary + '\n')
console.log(`wrote ${Object.keys(js).length} cases: ${familiesSummary}`)
