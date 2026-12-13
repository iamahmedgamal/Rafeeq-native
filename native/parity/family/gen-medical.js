// Fixture for the emergency card rules (utils/medicalCard.js 2.10.53).
// Run with TZ=Africa/Cairo node native/parity/family/gen-medical.js so the formatted expiry matches the test's zone.
const fs = require('fs')
const path = require('path')
const { pathToFileURL } = require('url')

const SRC = path.join(__dirname, '../legacy/medicalCard.mjs')
const OUT = path.join(__dirname, '../../../app/src/test/resources/family/medical.json')
const NOW = 1796000000000

async function main() {
  const m = await import(pathToFileURL(SRC).href)
  const fields = m.MEDICAL_FIELDS.map(([id, label, max]) => ({ id, label, max }))
  const durations = m.MEDICAL_DURATIONS.map(([hours, label]) => ({ hours, label }))

  const normInputs = [
    { name: 'plain', raw: { bloodType: 'O+', allergies: 'بنسلين' } },
    { name: 'control chars', raw: { allergies: 'بنسلين\u0000\u001fمكسرات' } },
    { name: 'whitespace collapse', raw: { conditions: '  ضغط   وسكر  ' } },
    { name: 'truncated', raw: { contactName: 'ا'.repeat(80) } },
    { name: 'unknown key ignored', raw: { nope: 'x', bloodType: 'A-' } },
    { name: 'empty', raw: {} }
  ].map(c => ({ name: c.name, raw: c.raw, expected: m.normalizeMedicalCard(c.raw) }))

  const hasData = [
    { name: 'empty', card: {} },
    { name: 'only spaces', card: { allergies: '   ' } },
    { name: 'one field', card: { bloodType: 'O+' } }
  ].map(c => ({ name: c.name, card: c.card, expected: m.hasMedicalData(c.card) }))

  const full = { bloodType: 'O+', allergies: 'بنسلين', conditions: 'ربو', medicines: 'فنتولين', contactName: 'منى', contactPhone: '01000000000' }
  const qr = [
    { name: 'empty card', nameArg: 'يوسف', card: {}, hours: 1 },
    { name: 'full one hour', nameArg: 'يوسف', card: full, hours: 1 },
    { name: 'full 24', nameArg: 'يوسف', card: full, hours: 24 },
    { name: 'unknown duration falls back to one hour', nameArg: 'يوسف', card: full, hours: 5 },
    { name: 'no name', nameArg: '', card: { bloodType: 'A+' }, hours: 1 },
    { name: 'long name cut', nameArg: 'ا'.repeat(80), card: { bloodType: 'A+' }, hours: 1 }
  ].map(c => {
    const out = m.buildMedicalQr(c.nameArg, c.card, c.hours, NOW)
    return { name: c.name, nameArg: c.nameArg, card: c.card, hours: c.hours, now: NOW, expected: out == null ? null : { text: out.text, expiresAt: out.expiresAt } }
  })

  const expired = [
    { name: 'before', expiresAt: NOW + 1, now: NOW },
    { name: 'exactly now', expiresAt: NOW, now: NOW },
    { name: 'after', expiresAt: NOW - 1, now: NOW }
  ].map(c => ({ ...c, expected: m.isMedicalQrExpired(c.expiresAt, c.now) }))

  fs.writeFileSync(OUT, JSON.stringify({ now: NOW, fields, durations, normInputs, hasData, qr, expired }, null, 1), 'utf8')
  console.log('medical fixture: ' + fields.length + ' fields, ' + qr.length + ' qr cases, ' + normInputs.length + ' normalize')
  console.log('qr expiry sample: ' + (qr[1].expected ? qr[1].expected.text.split('\n').pop() : 'none'))
}

main().catch(e => { console.error(e); process.exit(1) })
