#!/usr/bin/env node
// Lane A (Worship) parity fixtures.
//
// The legacy React app is the source of truth for behaviour. This script runs the
// legacy pure logic in node over a fixed set of inputs and writes:
//   native/parity/worship/out/js.json            legacy expectations, id -> string
//   native/parity/worship/generated/WorshipCases.kt   the same inputs as Kotlin literals
// ParityMain.kt computes the same ids from the Kotlin port and writes out/kt.json;
// compare.mjs diffs the two maps. Every value is a plain string so neither side needs
// a JSON parser or a serialization library.
//
// Run from the repo root:  node native/parity/worship/gen-fixtures.mjs [--write]
// WITHOUT --write it writes only native/parity/worship/out/. WITH --write it ALSO overwrites the fixture
// the parity test reads, app/src/test/resources/worship/js.json — so the tree's committed snapshot is
// replaced by today's legacy output. That is a deliberate act, not a side effect.

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
// The modules under test are vendored beside this harness (native/parity/legacy) so the project
// tree can rerun the comparison without the full legacy repo. Point RAFEEQ_LEGACY_ROOT at a legacy
// checkout to compare against the live source instead.
const repo = path.resolve(here, '../../..')
// Which tree the fixtures come from is a decision, not a default (main, 29 Dec 2026). This used to fall back to
// the repository root, where `src/utils/prayerCalendar.js` does not exist, so the documented command died at the
// first import with ERR_MODULE_NOT_FOUND - and the fixtures aged in silence. The fallback is NOT replaced with the
// vendored copy beside this harness: that tree is older than the one the committed fixture was generated from
// (dab2811c, "the fixture is generated from the live web tree again"), and regenerating from it rewrites 102
// accepted values and drops 46 cases - including the three deliberate divergences WorshipParityTest documents.
// A run that cannot find the legacy source now stops before it writes anything.
const legacyRoot = process.env.RAFEEQ_LEGACY_ROOT ? path.resolve(process.env.RAFEEQ_LEGACY_ROOT) : null
const legacyCalendar = legacyRoot ? path.join(legacyRoot, 'src/utils/prayerCalendar.js') : null
if (!legacyRoot || !fs.existsSync(legacyCalendar)) {
  console.error(
    'gen-fixtures: no legacy source.\n' +
    '  RAFEEQ_LEGACY_ROOT is ' + (legacyRoot ? legacyRoot + ' but ' + legacyCalendar + ' is missing' : 'not set') + '.\n' +
    '  Point it at the legacy web checkout that carries src/utils/prayerCalendar.js, for example:\n' +
    '    RAFEEQ_LEGACY_ROOT=/path/to/Rafeeq node native/parity/worship/gen-fixtures.mjs\n' +
    '  Nothing was written: WorshipCases.kt, MushafTables.kt, PrayerCityTables.kt and out/js.json are untouched.'
  )
  process.exit(1)
}
const outDir = path.join(here, 'out')
// The generated case literals live in the test source set so Gradle compiles them with the tests.
const genDir = path.resolve(repo, 'app/src/test/java/parity/worship')
fs.mkdirSync(outDir, { recursive: true })
fs.mkdirSync(genDir, { recursive: true })

// The legacy modules read localStorage for the stored preference keys. A plain Map
// standing in for it keeps the same code paths without a browser.
class MemStorage {
  constructor() { this.m = new Map() }
  getItem(k) { return this.m.has(k) ? this.m.get(k) : null }
  setItem(k, v) { this.m.set(k, String(v)) }
  removeItem(k) { this.m.delete(k) }
  clear() { this.m.clear() }
}
globalThis.localStorage = new MemStorage()

const mod = rel => import(pathToFileURL(path.join(legacyRoot, rel)).href)
const pc = await mod('src/utils/prayerCalendar.js')
const wh = await mod('src/utils/worshipHelpers.js')
const mc = await mod('src/utils/mushafCache.js')
const df = await mod('src/utils/dateFormat.js')
const cities = await mod('src/utils/prayerCities.js')
const wd = await mod('src/data/worship.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}

// Six functions the web removed on 28 Dec (mushafPngPageCandidates, mushafPngWidth, mushafPngPageUrl,
// mushafPngCacheKeyUrl, MUSHAF_IMAGE_SOURCE, wirdResumePage). The harness cannot ask the live tree for them any
// more, so their entries are CARRIED from the committed snapshot with the same inputs — dropping them would wax
// 27 entries out of a regression guard, which is worse than a pinned expectation whose source is named here.
// When the web grows an equivalent, delete the carry and case the new function.
const previousFixture = JSON.parse(fs.readFileSync(path.resolve(repo, 'app/src/test/resources/worship/js.json'), 'utf8'))
const carryReport = []
const carry = (family, inputsList) => {
  const prev = Object.entries(previousFixture)
    .filter(([id]) => id.split('#')[0] === family)
    .map(([, v]) => v)
  let carried = 0
  inputsList.forEach((inputs, i) => {
    if (prev[i] === undefined) return
    add(family, inputs, prev[i] === 'null' ? null : prev[i])
    carried += 1
  })
  carryReport.push(`${family}: carried ${carried}/${inputsList.length}`)
}

const TZ = 'Africa/Cairo'
const iso = s => Date.parse(s)
const j = arr => arr.join(',')
const nullStr = v => (v === null || v === undefined ? 'null' : v)

// ---------------------------------------------------------------- prayerCalendar
const dateKeyCases = [
  ['2026-12-04T22:30:00Z', TZ], ['2026-12-04T23:30:00Z', TZ], ['2026-01-01T00:05:00Z', TZ],
  ['2026-12-31T23:59:00Z', TZ], ['2026-12-04T22:30:00Z', 'UTC'], ['2026-06-15T12:00:00Z', 'Asia/Riyadh'],
  ['2026-03-01T00:00:00Z', 'America/Los_Angeles'], ['2026-11-20T09:00:00Z', 'Europe/London']
]
for (const [nowIso, zone] of dateKeyCases) {
  add('localDateKey', [iso(nowIso), zone], pc.localDateKey(new Date(nowIso), zone))
}

const instantCases = [
  ['2026-12-04', '04:52', TZ], ['2026-12-04', '23:59', TZ], ['2026-12-04', '00:00', TZ],
  ['2026-12-04', '4:52', TZ], ['2026-12-04', '24:00', TZ], ['2026-12-04', '04:60', TZ],
  ['2026-12-4', '04:52', TZ], ['2026-12-04', '', TZ], ['2026-07-01', '12:00', 'Asia/Riyadh'],
  ['2026-07-01', '12:00', 'America/Los_Angeles'], ['2026-01-15', '18:30', 'UTC'],
  ['2026-06-30', '19:45', TZ], ['2026-12-04', '04:52:30', TZ]
]
for (const [dk, time, zone] of instantCases) {
  const at = pc.prayerInstant(dk, time, zone)
  add('prayerInstant', [dk, time, zone], at ? at.getTime() : null)
}

const fmtCases = [
  ['04:52', 'ar'], ['16:05', 'ar'], ['12:00', 'ar'], ['00:10', 'ar'], ['9:05', 'ar'],
  ['04:52', 'en'], ['16:05', 'en'], ['12:00', 'en'], ['00:10', 'en'], ['23:59', 'en'],
  ['', 'ar'], ['25:00', 'ar'], ['04:60', 'ar'], ['—', 'ar']
]
for (const [v, lang] of fmtCases) add('formatPrayerTime', [v, lang], pc.formatPrayerTime(v, lang))

const methodCases = [
  [JSON.stringify({ id: 5, name: 'x' })], [JSON.stringify({ id: 4, name: 'y' })],
  [JSON.stringify({ id: 0 })], [JSON.stringify({ id: 21 })], [JSON.stringify({})],
  [''], ['null']
]
for (const [m] of methodCases) {
  const method = m === 'null' || m === '' ? null : JSON.parse(m)
  add('prayerMethodLabel', [m], pc.prayerMethodLabel(method))
}

// ---------------------------------------------------------------- upcoming days
const day = (dateKey, fajr = '04:52', isha = '18:35', timezone = TZ) => ({
  dateKey, timezone, timings: { Fajr: fajr, Dhuhr: '11:58', Asr: '15:05', Maghrib: '16:58', Isha: isha }
})
const upcomingSets = [
  { now: '2026-12-04T10:00:00Z', days: [day('2026-12-01'), day('2026-12-04'), day('2026-12-05'), day('2026-12-06'), day('2026-12-07'), day('2026-12-08'), day('2026-12-09'), day('2026-12-10'), day('2026-12-11'), day('2026-12-12')] },
  { now: '2026-12-04T21:30:00Z', days: [day('2026-12-04'), day('2026-12-05')] },
  { now: '2026-12-04T21:30:00Z', days: [day('2026-12-04')] },
  { now: '2026-12-04T21:30:00Z', days: [] }
]
for (const s of upcomingSets) {
  const days = s.days
  const got = pc.upcomingPrayerDays(days, new Date(s.now))
  add('upcomingPrayerDays',
    [iso(s.now), days.map(d => `${d.dateKey}|${d.timezone}|${d.timings.Fajr}|${d.timings.Isha}`).join(';')],
    got.length ? j(got.map(d => d.dateKey)) : '')
}

// ---------------------------------------------------------------- cities
for (const [name] of cities.PRAYER_CITIES) add('prayerCityLabel', [name], cities.prayerCityLabel(name))
add('prayerCityLabel', ['Atlantis'], cities.prayerCityLabel('Atlantis'))
add('prayerCityLabel', [''], cities.prayerCityLabel(''))

// ---------------------------------------------------------------- qibla
const qiblaCases = [[30.0444, 31.2357], [21.4225, 39.8262], [25.6872, 32.6396], [31.2001, 29.9187],
  [0, 0], [-33.8688, 151.2093], [40.7128, -74.006], [64.1466, -21.9426], [30.0, 31.2357], [21.4225, 100.0]]
for (const [lat, lng] of qiblaCases) {
  const q = wh.calcQiblaAngle(lat, lng)
  add('qibla', [lat, lng], `${q.degrees}|${q.dirLabel}`)
}

// ---------------------------------------------------------------- fasting reminder
const fastCases = []
for (const hijri of ['1-9-1448', '1-10-1448', '9-1-1448', '9-15-1448', '12-9-1448', '12-10-1448',
  '12-12-1448', '12-13-1448', '12-14-1448', '13-1-1448', '13-2-1448', '14-1-1448', '15-1-1448',
  '10-1-1448', '11-5-1448', '']) {
  for (const now of ['2026-12-04T09:00:00Z', '2026-12-07T09:00:00Z', '2026-12-06T09:00:00Z', '2026-12-10T09:00:00Z']) {
    fastCases.push([hijri, now])
  }
}
for (const [hijri, now] of fastCases) {
  const f = wh.getFastingReminder(hijri, new Date(now), TZ)
  add('fasting', [hijri, iso(now), TZ], f ? `${f.kind}|${f.title}|${f.detail}` : null)
}

// ---------------------------------------------------------------- next prayer
const timingsSets = [
  { Fajr: '04:52', Sunrise: '06:15', Dhuhr: '11:58', Asr: '15:05', Maghrib: '16:58', Isha: '18:35' },
  { Fajr: '04:52', Sunrise: '06:15', Dhuhr: '11:58', Asr: '15:05', Maghrib: '16:58', Isha: '18:35' }
]
const nextCases = [
  ['04:00', '2026-12-04T04:00:00+02:00'], ['05:30', '2026-12-04T05:30:00+02:00'],
  ['12:00', '2026-12-04T12:00:00+02:00'], ['15:30', '2026-12-04T15:30:00+02:00'],
  ['17:30', '2026-12-04T17:30:00+02:00'], ['18:40', '2026-12-04T18:40:00+02:00'],
  ['23:59', '2026-12-04T23:59:00+02:00'], ['00:10', '2026-12-05T00:10:00+02:00']
]
for (const [label, nowIso] of nextCases) {
  const np = wh.getNextPrayer(timingsSets[0], new Date(nowIso), timingsSets[1])
  add('nextPrayer', [nowIso, label], np ? `${np.key}|${np.label}|${np.time}|${np.minsLeft}` : null)
}
add('nextPrayer', ['2026-12-04T12:00:00+02:00', 'no-timings'], null)

// ---------------------------------------------------------------- month calendar
const monthLogs = [
  [JSON.stringify({}), 2026, 11],
  [JSON.stringify({ '2026-12-04': { Fajr: true, Dhuhr: true }, '2026-12-01': { Fajr: true, Dhuhr: true, Asr: true, Maghrib: true, Isha: true } }), 2026, 11],
  [JSON.stringify({ '2026-02-28': { Fajr: true, Dhuhr: true, Asr: true, Maghrib: true, Isha: true } }), 2026, 1]
]
for (const [log, year, month] of monthLogs) {
  const cal = wh.getMonthPrayerCalendar(JSON.parse(log), year, month)
  add('monthCalendar', [log, year, month],
    `${cal.startWeekday};` + cal.cells.map(c => `${c.day}:${c.done}/${c.total}`).join(','))
}

// ---------------------------------------------------------------- interval progress
const intervalCases = [
  ['2026-12-04T04:00:00+02:00'], ['2026-12-04T05:30:00+02:00'], ['2026-12-04T12:00:00+02:00'],
  ['2026-12-04T15:30:00+02:00'], ['2026-12-04T17:30:00+02:00'], ['2026-12-04T18:40:00+02:00'],
  ['2026-12-04T23:59:00+02:00'], ['2026-12-05T00:10:00+02:00'], ['2026-12-04T06:00:00+02:00']
]
for (const [nowIso] of intervalCases) {
  const p = wh.getPrayerIntervalProgress(timingsSets[0], new Date(nowIso), timingsSets[1])
  add('intervalProgress', [nowIso],
    p ? `${p.prevLabel}|${p.nextLabel}|${p.nextKey}|${p.nextTime}|${p.minsLeft}|${p.pct}|${p.urgencyColor}` : null)
}

// ---------------------------------------------------------------- dated prayer state
const datedSets = [
  {
    snapshot: { ...day('2026-12-04'), hijri: '23-6-1448', date: '04 Dec 2026', method: { id: 5 } },
    calendar: [day('2026-12-03'), day('2026-12-04'), day('2026-12-05')],
    now: ['2026-12-04T12:00:00Z', '2026-12-04T20:30:00Z', '2026-12-04T23:30:00Z']
  },
  {
    snapshot: null,
    calendar: [day('2026-12-04'), day('2026-12-05')],
    now: ['2026-12-04T12:00:00Z']
  },
  {
    snapshot: { ...day('2026-12-04', '04:52', '18:35', 'UTC'), timezone: 'UTC' },
    calendar: [day('2026-12-04', '04:52', '18:35', 'UTC')],
    now: ['2026-12-04T12:00:00Z']
  }
]
for (const s of datedSets) {
  for (const nowIso of s.now) {
    const st = wh.getDatedPrayerState(s.snapshot, s.calendar, new Date(nowIso))
    const next = st.next ? `${st.next.key},${st.next.label},${st.next.dateKey},${st.next.time},${st.next.minsLeft}` : 'none'
    const prog = st.progress ? `${st.progress.pct},${st.progress.urgencyColor},${st.progress.minsLeft},${st.progress.nextLabel}` : 'none'
    const timingsSpec = d => ['Fajr', 'Dhuhr', 'Asr', 'Maghrib', 'Isha'].map(k => d.timings[k]).join(',')
    add('datedState',
      [iso(nowIso),
        s.snapshot ? `${s.snapshot.dateKey}|${s.snapshot.timezone}|${timingsSpec(s.snapshot)}` : '',
        s.calendar.map(d => `${d.dateKey}|${d.timezone}|${timingsSpec(d)}`).join(';')],
      `${st.todayKey}|${st.timezone}|${next}|${prog}|${st.today ? st.today.dateKey : 'none'}`)
  }
}

// ---------------------------------------------------------------- mushaf indexing
for (let p = 1; p <= 604; p++) add('surahForPage', [p], mc.surahForPage(p))
for (let p = 1; p <= 604; p++) add('juzForPage', [p], mc.juzForPage(p))
for (let p = 1; p <= 604; p += 37) add('svgUrl', [p], mc.mushafSvgUrl(p))
// PNG path, probe-gated (Phase 1, 2.10.59): NO live PNG page URL is verified — the 2026-12-09
// live check found files.quran.app 404, cdn.islamic.network 403, android.quran.com HTML.
// Parity therefore pins the probe contract, never a URL: the candidate patterns (the probe,
// not this list, decides whether any of them is ever used), the template substitution, the
// width choice and the cache key. mushafPngUrl (cdn.islamic.network, 403) is deliberately
// NOT cased here — casing it would re-enshrine a dead URL as an expectation.
const PNG_TEMPLATE = 'https://files.quran.app/hafs/madani/madani_1441/{width}/{page}.png'
if (typeof mc.mushafPngPageCandidates === 'function') {
  for (const p of [1, 42, 604]) add('pngCandidates', [p], j(mc.mushafPngPageCandidates(p)))
  for (const p of [1, 42, 604]) add('pngCandidates1024', [p], j(mc.mushafPngPageCandidates(p, 1024)))
  add('pngWidth', ['node'], mc.mushafPngWidth())
  for (const p of [1, 604]) add('pngCacheKey', [p], mc.mushafPngCacheKeyUrl(p))
  const PNG_TEMPLATE = 'https://files.quran.app/hafs/madani/madani_1441/{width}/{page}.png'
  for (const p of [1, 42, 604]) add('pngPageUrl', [p, PNG_TEMPLATE], mc.mushafPngPageUrl(p, PNG_TEMPLATE))
  add('pngPageUrl', ['1', ''], mc.mushafPngPageUrl(1, ''))
  add('pngPageUrl', ['1', 'null'], mc.mushafPngPageUrl(1, null))
  add('mushafImageSource', [], `${mc.MUSHAF_IMAGE_SOURCE.name}|${mc.MUSHAF_IMAGE_SOURCE.url}|${mc.MUSHAF_IMAGE_SOURCE.text}`)
} else {
  // Removed from the web (28 Dec): carried, with the inputs the removed functions took.
  carry('pngCandidates', [[1], [42], [604]])
  carry('pngCandidates1024', [[1], [42], [604]])
  carry('pngWidth', [['node']])
  carry('pngCacheKey', [[1], [604]])
  carry('pngPageUrl', [[1, PNG_TEMPLATE], [42, PNG_TEMPLATE], [604, PNG_TEMPLATE], ['1', ''], ['1', 'null']])
  carry('mushafImageSource', [[]])
}
add('mushafFrameAspect', [], mc.MUSHAF_FRAME_ASPECT)
const boxSig = b => b ? `${b.x}|${b.y}|${b.w}|${b.h}` : 'null'
for (const svg of [
  '<svg><path d="M10,20 c1,2 3,4 5,6 z"/></svg>',
  '<svg><path d="M0,0 L100,0 L100,50 L0,50 z"/></svg>',
  '<svg><path d="M10,10 A 5,5 0 0,1 20,20"/></svg>',
  '<svg></svg>',
  ''
]) add('mushafInkBox', [svg], boxSig(mc.mushafInkBox(svg)))
const box = (x, y, w, h) => ({ x, y, w, h })
for (const [a, b] of [
  [box(0, 0, 10, 10), box(5, 5, 10, 10)],
  [null, box(1, 2, 3, 4)],
  [box(1, 2, 3, 4), null],
  [null, null]
]) add('mushafUnionBox', [JSON.stringify(a), JSON.stringify(b)], boxSig(mc.mushafUnionBox(a, b)))
for (const text of [
  '<svg data-surah="2" viewBox="0 0 10 10"></svg>',
  '<svg><g data-surah="114"></g></svg>',
  '<svg data-surah="115"></svg>',
  '<svg data-surah="0"></svg>',
  '', 'no surah here'
]) add('firstSurahInSvg', [text], mc.firstSurahInSvg(text))
for (const svg of [
  '<svg viewBox="0 0 100 200"></svg>',
  '<svg viewBox="-5.5,3.25,120.5,240.75"></svg>',
  '<svg viewBox="0 0 0 200"></svg>',
  '<svg></svg>', 'not svg'
]) add('cropMushafSvg', [svg], mc.cropMushafSvg(svg))
for (const svg of ['<svg>' + 'x'.repeat(500) + '</svg>', '<svg></svg>', '<svg>' + 'x'.repeat(500), '']) {
  add('isValidMushafSvg', [svg], mc.isValidMushafSvg(svg))
}

// ---------------------------------------------------------------- reciters (16, Phase 1)
add('reciters', [], `${wd.RECITERS.length}|${wd.RECITERS.map(r => r.id).join(',')}`)
for (const r of wd.RECITERS) {
  add('surahAudioUrls', [r.id, 1], j(wd.surahAudioUrls(r.id, 1)))
  add('surahAudioUrls', [r.id, 114], j(wd.surahAudioUrls(r.id, 114)))
}
for (const [rid, s, a] of [['ar.husary', 2, 152], ['ar.husary-muallim', 2, 152], ['ar.alafasy', 1, 1], ['ar.shuraym', 36, 1], ['ar.unknown', 2, 3]]) {
  add('ayahAudioUrls', [rid, s, a], j(wd.buildEveryAyahUrls(rid, s, a)))
}

// ---------------------------------------------------------------- date format
for (const v of ['2026-12-04', 'on 2026-12-04 and 2026-01-01', 'no date', '2026-12-04T10:00', '12026-12-04']) {
  add('dmy', [v], df.dmy(v))
}
for (const v of ['2026-12-04', '04/12/2026', '', '2026-12-4']) add('isoToDmy', [v], df.isoToDmy(v))
for (const v of ['4/12/2026', '04.12.2026', '04-12-2026', '31/2/2026', '29/2/2024', '1/1/2026', '', 'abc']) {
  add('dmyToIso', [v], df.dmyToIso(v))
}
for (const v of ['4', '04', '041', '0412', '04122026', '0412202699', 'abc', '']) add('maskDmy', [v], df.maskDmy(v))
for (const v of ['23-6-1448', '9-12-1447', '1-1-1448', '30-9-1448', 'x', '', '13-13-1448']) {
  add('hijriApiToWords', [v], df.hijriApiToWords(v))
}
for (const m of [0, 1, 59, 60, 61, 119, 120, 121, 1440, -5]) add('remainingAr', [m], df.remainingAr(m))
// Phase 1 additions: dmyTime is gone (replaced by arDateTime, words not digits); weekdayAr /
// hijriWords take an explicit zone (the phone's zone by default — pinned to Cairo here so the
// expectation is reproducible); todayIso / dateFieldError / arDate / arTime are new.
for (const v of ['2026-12-09', '09/12/2026', '2026-13-01', '', 'x']) add('arDate', [v], df.arDate(v))
for (const v of ['2026-12-09T08:02:00+02:00', '2026-12-09T08:02:00Z']) {
  add('arDateTime', [v, TZ], df.arDateTime(v, { timeZone: TZ }))
  add('arDateTimeNoTime', [v, TZ], df.arDateTime(v, { time: false, timeZone: TZ }))
}
for (const v of ['2026-12-09T10:00:00Z', '2026-01-01T00:30:00Z']) add('todayIso', [v, TZ], df.todayIso(new Date(v), TZ))
for (const [t, opts] of [
  ['04/12/2026', {}], ['04/12/2026', { min: '2026-01-01' }], ['01/01/2020', { min: '2026-01-01' }],
  ['01/01/2030', { max: '2026-12-31' }], ['99/99/9999', {}], ['04/12/20', {}]
]) add('dateFieldError', [t, JSON.stringify(opts)], df.dateFieldError(t, opts))
for (const v of ['14:30', '02:05', '23:59', '24:00', 'abc', '']) add('arTime', [v], df.arTime(v))

// ---------------------------------------------------------------- khatma + tasbeeh
// Copied verbatim from the inline logic in src/components/Worship.jsx (streak, pages per day).
const streakOf = (done, todayKey) => {
  let n = 0
  const d = new Date(todayKey + 'T00:00:00Z')
  if (!done[d.toISOString().slice(0, 10)]) d.setUTCDate(d.getUTCDate() - 1)
  while (done[d.toISOString().slice(0, 10)]) { n++; d.setUTCDate(d.getUTCDate() - 1) }
  return n
}
const streakSets = [
  [{}, '2026-12-04'],
  [{ '2026-12-04': true }, '2026-12-04'],
  [{ '2026-12-03': true }, '2026-12-04'],
  [{ '2026-12-04': true, '2026-12-03': true, '2026-12-02': true }, '2026-12-04'],
  [{ '2026-12-04': true, '2026-12-02': true }, '2026-12-04'],
  [{ '2026-11-30': true, '2026-12-01': true }, '2026-12-01']
]
for (const [done, today] of streakSets) {
  add('khatmaStreak', [JSON.stringify(done), today], streakOf(done, today))
}
for (const days of [15, 30, 60, 7]) {
  add('khatmaPlan', [days], `${Math.ceil(604 / days)}|${Math.ceil(604 / days / 5)}`)
}

// ---------------------------------------------------------------- wird resume (Home reads this)
const wr = await mod('src/utils/wirdResume.js')
const wirdSeeds = [
  {},
  { rafeeq_last_mushaf_page: '1' },
  { rafeeq_last_mushaf_page: '42', rafeeq_last_mushaf_surah: JSON.stringify({ num: 2, name: 'البقرة' }) },
  { rafeeq_last_mushaf_page: '1', rafeeq_mushaf_bookmarks: JSON.stringify([1, 5]) },
  { rfq_wird_last_read: JSON.stringify({ page: 50, surahNum: 2, surahName: 'البقرة', at: 123 }) },
  { rfq_wird_last_read: 'not json' },
  { rfq_quran_audio_resume: JSON.stringify({ page: 7, ayah: 3, surah: 2, surahName: 'البقرة', mode: 'surah', reciter: 'ar.alafasy', at: Date.parse('2026-12-01T00:00:00Z') }) },
  { rfq_quran_audio_resume: JSON.stringify({ page: 7, ayah: 3, surah: 2, at: Date.parse('2026-10-01T00:00:00Z') }), rafeeq_last_mushaf_page: '99' },
  { rfq_quran_audio_resume: JSON.stringify({ page: 0, ayah: 0 }) },
  { rafeeq_last_mushaf_page: 'abc', rafeeq_mushaf_bookmarks: JSON.stringify([3, 'x', 0]) }
]
const nowMs = Date.parse('2026-12-04T21:30:00Z')
// the legacy wird reader stamps Date.now(); pin it so the expectation is reproducible
Date.now = () => nowMs
const audioSig = a => a ? `${a.page},${a.ayah},${a.surah},${a.surahName},${a.mode},${a.reciter}` : 'none'
for (const seed of wirdSeeds) {
  globalThis.localStorage = new MemStorage()
  for (const [k, v] of Object.entries(seed)) globalThis.localStorage.setItem(k, v)
  const r = wr.readWirdResume()
  add('readWirdResume', [JSON.stringify(seed), nowMs],
    r ? `${r.page}|${r.surahNum}|${r.surahName}|${audioSig(r.audio)}|${r.bookmarked}|${r.at}|${wr.wirdResumeLabel(r)}` : 'null')
  add('readBookmarks', [JSON.stringify(seed)], j(wr.readBookmarks()))
  // Phase 1 (item 16): wirdResumePage() is the single source of truth for the resume page —
  // the button opens this, never lastPage (which defaults to 1 = Al-Fatiha). wirdSurahLabel
  // is the surah-only line for the home card (the page number already sits in its badge).
  if (typeof wr.wirdResumePage === 'function') add('wirdResumePage', [JSON.stringify(seed), nowMs], wr.wirdResumePage())
  add('wirdSurahLabel', [JSON.stringify(seed), nowMs], r ? wr.wirdSurahLabel(r) : '')
}
if (typeof wr.wirdResumePage !== 'function') {
  // Removed from the web (28 Dec): carried for every seed, in the loop's own order.
  carry('wirdResumePage', wirdSeeds.map(seed => [JSON.stringify(seed), nowMs]))
}
const saveCases = [
  [{ page: 12, ayah: 4, surah: 3, surahName: 'آل عمران', mode: 'surah', reciter: 'ar.husary' }],
  [{ page: 0, ayah: 1 }],
  [{ page: 604, ayah: 6, surah: 114, surahName: '  الناس  ', mode: 'page', reciter: '' }]
]
for (const [entry] of saveCases) {
  globalThis.localStorage = new MemStorage()
  const ok = wr.saveAudioResume(entry)
  add('saveAudioResume', [JSON.stringify(entry), nowMs], `${ok}|${globalThis.localStorage.getItem('rfq_quran_audio_resume') || ''}`)
}
for (const page of [1, 42, 0, 605]) {
  globalThis.localStorage = new MemStorage()
  const ok = wr.markWirdRead({ page, surahNum: 2, surahName: 'البقرة' })
  add('markWirdRead', [page, nowMs], `${ok}|${globalThis.localStorage.getItem('rfq_wird_last_read') || ''}`)
}

// ---------------------------------------------------------------- write outputs
// A JSON string literal is a valid Kotlin string literal once `$` is escaped.
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')

const ktLines = []
ktLines.push('// GENERATED by native/parity/worship/gen-fixtures.mjs - do not edit by hand.')
ktLines.push('package parity.worship')
ktLines.push('')
ktLines.push('object WorshipCases {')
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  ktLines.push(`    val ${fam} = listOf(`)
  // A case with no inputs (mushafFrameAspect, reciters) used to be written as `listOf()`, which is
  // List<Nothing> and fails the Kotlin compile with "Not enough information to infer type variable T".
  for (const r of rows) ktLines.push(
    r.inputs.length === 0 ? '        listOf<String>(),' : `        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  ktLines.push('    )')
}
ktLines.push('}')
const ktFile = ktLines.join('\n') + '\n'

fs.writeFileSync(path.join(genDir, 'WorshipCases.kt'), ktFile)
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js, null, 0) + '\n')
fs.mkdirSync(path.resolve(repo, 'app/src/test/resources/worship'), { recursive: true })
fs.mkdirSync(path.resolve(repo, 'app/src/test/resources/expenses'), { recursive: true })
// This line writes over the fixture the parity test reads — a generator run used to replace the
// committed 1638-case snapshot with whatever the vendored legacy produces today (1600 cases, 50 moved
// values) without anyone noticing. So the overwrite is opt-in: pass --write. Without it the run only
// fills out/ and the tree stays untouched.
for (const line of carryReport) console.log('carry —', line)
// Families where the port is deliberately AHEAD of the web (WorshipParityMain.PORT_AHEAD_FAMILIES, main 28 Dec):
// `fasting` was on this list until 29 Dec: the committed fixture held the port's «شهر رمضان المبارك» for a Ramadan
// day, but the web fixed that line on 28 Dec and the fixture was the stale side. The committed fixture is a
// snapshot, not the source of truth (main, 29 Dec 2026), so fasting takes the new tree's answer now.
// the web carries a bug the port fixed, and the committed fixture holds the port's answer. A plain regeneration
// would write the web's bug back over it and the parity test would go green on the bug - so these families are
// held back from the fixture and named on every run (main, 29 Dec 2026).
const PORT_AHEAD_FAMILIES = new Set([
  'readWirdResume',   // the web trusts a stored surahNum; the port derives the surah from the page
  'wirdSurahLabel',   // same
  'arTime',           // 24:00 and an invalid input, which the port answers «12:00 ص» and «—» for
  'surahAudioUrls',   // the port returns the mirror beside the primary
  'ayahAudioUrls',    // same
])
const heldFamilies = new Set()
const write = process.argv.includes('--write')
const fixturePath = path.resolve(repo, 'app/src/test/resources/worship/js.json')
if (write) {
  // Merge, do not copy: the new tree wins for every family that is not held back, and the committed answer
  // stays for the ones that are. A held family that is absent from the committed fixture is reported rather
  // than invented.
  const committed = fs.existsSync(fixturePath) ? JSON.parse(fs.readFileSync(fixturePath, 'utf8')) : {}
  const merged = {}
  for (const [k, v] of Object.entries(committed)) {
    const fam = k.split('#')[0]
    if (PORT_AHEAD_FAMILIES.has(fam)) { merged[k] = v; heldFamilies.add(fam) }
  }
  for (const [k, v] of Object.entries(js)) {
    const fam = k.split('#')[0]
    if (!PORT_AHEAD_FAMILIES.has(fam)) merged[k] = v
  }
  fs.writeFileSync(fixturePath, JSON.stringify(merged, null, 0) + '\n')
  console.log(`fixture written: ${Object.keys(merged).length} cases; held back: ${[...heldFamilies].sort().join(', ') || 'none'}`)
} else console.log('app/src/test/resources/worship/js.json NOT touched (pass --write to overwrite the committed fixture)')
console.log(`port-ahead families held back from the fixture: ${[...PORT_AHEAD_FAMILIES].sort().join(', ')}`)
const familiesSummary = families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')
fs.writeFileSync(path.join(outDir, 'families.txt'), familiesSummary + '\n')
console.log(`wrote ${Object.keys(js).length} cases: ${familiesSummary}`)

// ---------------------------------------------------------------- data tables
// The tables themselves (juz/surah page starts, governorate coordinates) are data the
// legacy app already ships; they are exported to Kotlin so the port cannot drift by a typo.
const mushafTables = [
  '// GENERATED by native/parity/worship/gen-fixtures.mjs from src/utils/mushafCache.js',
  'package eg.rafeeq.app.worship',
  '',
  'object MushafTables {',
  `    val JUZ_START_PAGES = listOf(${mc.JUZ_START_PAGES.join(', ')})`,
  `    val SURAH_START_PAGES = listOf(${mc.SURAH_START_PAGES.join(', ')})`,
  '}',
  ''
].join('\n')

const cityTables = [
  '// GENERATED by native/parity/worship/gen-fixtures.mjs from src/utils/prayerCities.js',
  'package eg.rafeeq.app.worship',
  '',
  'object PrayerCityTables {',
  `    val CITIES = listOf(${cities.PRAYER_CITIES.map(([n, l]) => `${ktStr(n)} to ${ktStr(l)}`).join(', ')})`,
  `    val COORDS = mapOf(${Object.entries(cities.PRAYER_CITY_COORDS).map(([k, v]) => `${ktStr(k)} to (${v[0]} to ${v[1]})`).join(', ')})`,
  '}',
  ''
].join('\n')

fs.writeFileSync(path.join(genDir, 'MushafTables.kt'), mushafTables)
fs.writeFileSync(path.join(genDir, 'PrayerCityTables.kt'), cityTables)
console.log(`tables: ${mc.JUZ_START_PAGES.length} juz, ${mc.SURAH_START_PAGES.length} surahs, ${cities.PRAYER_CITIES.length} cities`)
