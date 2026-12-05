// Fixture for the vitals rules (utils/vitals.js 2.10.53): normalisation, classification, formatting, series.
// Run: node native/parity/family/gen-vitals.js
const fs = require('fs')
const path = require('path')
const { pathToFileURL } = require('url')

const SRC = path.join(__dirname, '../legacy/vitals.mjs')
const OUT = path.join(__dirname, '../../../app/src/test/resources/family/vitals.json')

const NOW = 1796000000000 // fixed instant

async function main() {
  const m = await import(pathToFileURL(SRC).href)

  const types = m.VITAL_TYPES.map(t => ({
    id: t.id, label: t.label, unit: t.unit, decimals: !!t.decimals, pulse: !!t.pulse,
    fields: t.fields.map(([id, label, min, max]) => ({ id, label, min, max })),
    contexts: (t.contexts || []).map(([id, label]) => ({ id, label }))
  }))

  const normCases = [
    { name: 'bp ok', type: 'bp', memberId: 'c1', raw: { sys: '120', dia: '80', pulse: '72' } },
    { name: 'bp comma decimal', type: 'bp', memberId: 'c1', raw: { sys: '12,0', dia: '8,0' } },
    { name: 'bp below range', type: 'bp', memberId: 'c1', raw: { sys: '30', dia: '80' } },
    { name: 'bp missing field', type: 'bp', memberId: 'c1', raw: { sys: '120' } },
    { name: 'temp one decimal', type: 'temp', memberId: 'c1', raw: { v: '37.86' } },
    { name: 'temp rounds', type: 'temp', memberId: 'c1', raw: { v: '38.44' } },
    { name: 'sugar default ctx', type: 'sugar', memberId: 'c1', raw: { v: '95' } },
    { name: 'sugar after meal', type: 'sugar', memberId: 'c1', raw: { v: '150', ctx: 'after' } },
    { name: 'sugar bad ctx', type: 'sugar', memberId: 'c1', raw: { v: '150', ctx: 'nonsense' } },
    { name: 'spo2 integer', type: 'spo2', memberId: 'c1', raw: { v: '97.4' } },
    { name: 'pulse out of range', type: 'pulse', memberId: 'c1', raw: { v: '400' } },
    { name: 'weight decimal', type: 'weight', memberId: 'c1', raw: { v: '12.34' } },
    { name: 'no member', type: 'weight', memberId: '', raw: { v: '12' } },
    { name: 'unknown type', type: 'nope', memberId: 'c1', raw: { v: '1' } },
    { name: 'note trimmed and cut', type: 'temp', memberId: 'c1', raw: { v: '37', note: '  كلمة   كلمة  ' + 'ا'.repeat(140) } },
    { name: 'at kept', type: 'temp', memberId: 'c1', raw: { v: '37', at: NOW - 1000 } }
  ].map(c => {
    const out = m.normalizeReading({ ...c.raw, type: c.type, memberId: c.memberId, id: 'x' }, NOW)
    return {
      name: c.name, type: c.type, memberId: c.memberId, raw: c.raw, now: NOW,
      expected: out == null ? null : {
        type: out.type, memberId: out.memberId, at: out.at, note: out.note,
        values: Object.fromEntries(Object.entries(out).filter(([k]) => ['v', 'sys', 'dia'].includes(k))),
        pulse: out.pulse === undefined ? null : out.pulse,
        ctx: out.ctx === undefined ? null : out.ctx
      }
    }
  })

  const readings = [
    { type: 'bp', sys: 118, dia: 76 },
    { type: 'bp', sys: 132, dia: 84 },
    { type: 'bp', sys: 145, dia: 92 },
    { type: 'bp', sys: 182, dia: 121 },
    { type: 'bp', sys: 76, dia: 45 },
    { type: 'bp', sys: 85, dia: 55 },
    { type: 'temp', v: 41 },
    { type: 'temp', v: 39.2 },
    { type: 'temp', v: 37.9 },
    { type: 'temp', v: 36.5 },
    { type: 'temp', v: 34.6 },
    { type: 'temp', v: 35.5 },
    { type: 'spo2', v: 88 },
    { type: 'spo2', v: 93 },
    { type: 'spo2', v: 98 },
    { type: 'sugar', v: 60, ctx: 'fasting' },
    { type: 'sugar', v: 310, ctx: 'random' },
    { type: 'sugar', v: 210, ctx: 'after' },
    { type: 'sugar', v: 150, ctx: 'after' },
    { type: 'sugar', v: 120, ctx: 'after' },
    { type: 'sugar', v: 130, ctx: 'fasting' },
    { type: 'sugar', v: 90, ctx: 'fasting' },
    { type: 'sugar', v: 210, ctx: 'random' },
    { type: 'sugar', v: 140, ctx: 'random' },
    { type: 'pulse', v: 35 },
    { type: 'pulse', v: 160 },
    { type: 'pulse', v: 110 },
    { type: 'pulse', v: 55 },
    { type: 'pulse', v: 72 },
    { type: 'weight', v: 22.4 },
    { type: 'bp', sys: 130, dia: 85 },
    { type: 'spo2', v: 95 }
  ]
  const classify = []
  for (const adult of [true, false]) {
    for (const r of readings) {
      const full = { ...r, id: 'r', memberId: 'c1', at: NOW, note: '' }
      const out = m.classifyReading(full, { adult })
      classify.push({
        name: r.type + ' ' + JSON.stringify(r) + (adult ? ' adult' : ' child'),
        reading: full, adult,
        expected: { level: out.level, label: out.label, note: out.note, red: out.red }
      })
    }
  }

  const format = readings.slice(0, 6).map((r, i) => ({
    name: 'format ' + i, reading: { ...r, id: 'r' + i, memberId: 'c1', at: NOW, note: '' }, expected: m.formatReading({ ...r, id: 'r' + i, memberId: 'c1', at: NOW })
  }))
  format.push({ name: 'format null', reading: null, expected: '' })

  const memberReadings = [
    { id: 'a', memberId: 'c1', type: 'bp', sys: 120, dia: 80, at: NOW - 3000 },
    { id: 'b', memberId: 'c1', type: 'bp', sys: 130, dia: 85, at: NOW - 1000 },
    { id: 'c', memberId: 'c2', type: 'bp', sys: 140, dia: 90, at: NOW - 2000 },
    { id: 'd', memberId: 'c1', type: 'temp', v: 37.5, at: NOW - 500 }
  ].map(r => ({ ...r, note: '' }))
  const readingsFor = [
    { name: 'member c1 all', memberId: 'c1', type: null, ids: m.readingsFor(memberReadings, 'c1').map(r => r.id) },
    { name: 'member c1 bp', memberId: 'c1', type: 'bp', ids: m.readingsFor(memberReadings, 'c1', 'bp').map(r => r.id) },
    { name: 'member c2', memberId: 'c2', type: null, ids: m.readingsFor(memberReadings, 'c2').map(r => r.id) }
  ]
  const series = [
    { name: 'bp series', type: 'bp', rows: m.readingsFor(memberReadings, 'c1', 'bp'), expected: m.seriesOf(m.readingsFor(memberReadings, 'c1', 'bp')) },
    { name: 'temp series', type: 'temp', rows: m.readingsFor(memberReadings, 'c1', 'temp'), expected: m.seriesOf(m.readingsFor(memberReadings, 'c1', 'temp')) }
  ]

  const add = m.addReading([], { type: 'temp', memberId: 'c1', v: '38.2', at: NOW }, NOW)
  const addBad = m.addReading([], { type: 'temp', memberId: 'c1', v: '99', at: NOW }, NOW)

  fs.writeFileSync(OUT, JSON.stringify({
    disclaimer: m.VITAL_DISCLAIMER,
    maxReadings: m.MAX_READINGS,
    types, normCases, classify, format, memberReadings, readingsFor, series,
    add: add == null ? null : { size: add.length, type: add[0].type, v: add[0].v },
    addBad: addBad == null ? null : addBad.length
  }, null, 1), 'utf8')

  console.log('vitals fixture: ' + types.length + ' types, ' + normCases.length + ' normalize, ' + classify.length + ' classify, ' + format.length + ' format')
  console.log('levels: ' + [...new Set(classify.map(c => c.expected.level))].join(', '))
}

main().catch(e => { console.error(e); process.exit(1) })
