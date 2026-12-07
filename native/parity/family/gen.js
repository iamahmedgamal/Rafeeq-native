#!/usr/bin/env node
// Family (lane D) fixtures: the legacy JavaScript decides every case, the Kotlin port must agree.
// Run from the project root: node native/parity/family/gen.js
import fs from 'node:fs'
import { arCount, MEMBERS_FORMS } from '../legacy/arPlural.mjs'
import { addMonthsClamped, nextVaccineStage } from '../legacy/familyDates.mjs'
import { manualMedicationSchedule } from '../legacy/manualMedication.mjs'
import { reminderEntitlements, selectionWithinLimit, isPersonalMember, isChildMember, entitlementPolicy, ENTITLEMENT_DEFAULTS } from '../legacy/entitlements.mjs'
import { buildFamilyItems, proExpiryReminders, hasAffectedSchedules, __store } from '../legacy/familyReminders.mjs'

// calcAge, copied verbatim from components/Family.jsx:47-59. The only change is the `now` argument
// instead of `new Date()`, so a fixture is reproducible; the month/day arithmetic is untouched.
function calcAge(birthStr, now) {
  if (!birthStr) return { months: 0, label: '' }
  const b = new Date(birthStr), n = new Date(now)
  if (isNaN(b.getTime()) || b > n) return { months: 0, label: 'حديث الولادة' }
  let y = n.getFullYear() - b.getFullYear(), m = n.getMonth() - b.getMonth(), d = n.getDate() - b.getDate()
  if (d < 0) { m--; d += new Date(n.getFullYear(), n.getMonth(), 0).getDate() }
  if (m < 0) { y--; m += 12 }
  const parts = []
  if (y > 0) parts.push(`${y} سنة`)
  if (m > 0) parts.push(`${m} شهر`)
  if (y < 2 && (d > 0 || parts.length === 0)) parts.push(`${d} يوم`)
  return { months: y * 12 + m, label: parts.join(' و ') }
}

const NOW = Date.parse('2026-12-05T10:00:00+02:00')
const iso = (d) => (d instanceof Date ? d.toISOString() : d)

const ageCases = [
  ['2025-12-05', NOW], ['2026-01-20', NOW], ['2024-06-01', NOW], ['2026-12-06', NOW], ['', NOW],
  ['2026-11-30', NOW], ['2020-02-29', NOW]
].map(([birth, now]) => ({ birth, now: new Date(now).toISOString(), expect: calcAge(birth, now) }))

const dateCases = [
  ['2026-01-31', 1], ['2024-01-31', 1], ['2026-08-31', 6], ['2026-12-31', 2], ['2026-03-15', 0]
].map(([d, m]) => ({ date: d, months: m, expect: iso(addMonthsClamped(new Date(d + 'T00:00:00Z'), m)).slice(0, 10) }))

const stageRows = [
  { stage: 's0', months: 0, label: 'الميلاد' }, { stage: 's2', months: 2, label: 'شهرين' },
  { stage: 's4', months: 4, label: '٤ شهور' }, { stage: 's12', months: 12, label: 'سنة' }
]
const incompleteSets = [[], ['s0'], ['s2'], ['s0', 's2', 's4'], ['s4', 's12']]
const nextStageCases = []
for (const set of incompleteSets) {
  for (const birth of ['2026-12-01', '2026-09-01', '2025-12-01', '']) {
    const got = nextVaccineStage(stageRows, birth, (st) => set.includes(st.stage), NOW)
    nextStageCases.push({
      birth, incomplete: set, now: new Date(NOW).toISOString(),
      expect: got ? { stage: got.stage.stage, days: got.days, overdue: got.overdue, missed: got.missed, missedStage: got.missedStage ? got.missedStage.stage : null } : null
    })
  }
}

const medCases = [
  { hours: 8, days: 5, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 24, days: 90, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 6, days: '', ongoing: true, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 0, days: 5, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 25, days: 5, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 8, days: 91, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' },
  { hours: 8, days: 5, ongoing: false, startAt: '' },
  { hours: 8, days: 0, ongoing: false, startAt: '2026-12-05T09:00:00.000Z' }
].map((input) => {
  try {
    return { input, ok: true, expect: manualMedicationSchedule(input) }
  } catch (e) {
    return { input, ok: false, error: e.message }
  }
})

const arCases = [0, 1, 2, 3, 10, 11, 25, -3].map((n) => ({ n, expect: arCount(n, MEMBERS_FORMS) }))

const members = [
  { id: 'self', name: 'أنا', relation: 'شخصي', birthDate: '1996-12-21', vaccines: [] },
  { id: 'c1', name: 'طفل ١', relation: 'طفل', birthDate: '2026-10-01', vaccines: [] },
  { id: 'c2', name: 'طفل ٢', relation: 'طفلة', birthDate: '2024-05-01', vaccines: ['v1'] },
  { id: 'a1', name: 'بالغ', relation: 'الزوجة', birthDate: '1995-03-01', vaccines: [] }
]
const START = new Date(NOW + 3600000).toISOString()
const meds = [
  { id: 'm1', memberId: 'self', name: 'باراسيتامول', dose: '5 مل', hrs: 8, total: 4, taken: 0, startAt: START },
  { id: 'm2', memberId: 'c1', name: 'قطرة', dose: '2 نقط', hrs: 8, total: 3, taken: 0, startAt: START },
  { id: 'm3', memberId: 'c1', name: 'شراب', dose: '5 مل', hrs: 12, total: 2, taken: 0, startAt: START },
  { id: 'm4', memberId: 'a1', name: 'حديد', dose: 'قرص', hrs: 24, total: 2, taken: 0, startAt: START },
  { id: 'm5', memberId: 'self', name: 'منتهي', dose: 'قرص', hrs: 8, total: 10, taken: 10, startAt: START },
  { id: 'm6', memberId: 'c2', name: 'فيتامين', dose: '5 مل', hrs: 24, total: 3, taken: 0, startAt: START, ongoing: true }
]
const selectionCases = [
  { records: members.filter(isChildMember), selected: [], limit: 1 },
  { records: members.filter(isChildMember), selected: ['c2', 'c1'], limit: 1 },
  { records: members.filter(isChildMember), selected: ['c1', 'c1'], limit: 2 },
  { records: members.filter(isChildMember), selected: ['x'], limit: 1 }
].map((c) => ({ selected: c.selected, limit: c.limit, expect: selectionWithinLimit(c.records, c.selected, c.limit) }))

const items = buildFamilyItems(members, meds, [{ id: 'f1', memberId: 'c1', remindAt: new Date(NOW + 3 * 3600000).toISOString() }], true,
  [{ stage: 's2', months: 2, label: 'شهرين', mandatory: [{ id: 'v1' }, { id: 'v2', supplement: true }] }])
const itemRows = items.map((it) => ({ memberId: it.memberId, medId: it.medId || null, key: it.key, at: it.at.toISOString(), title: it.title, body: it.body }))

const entCases = [
  { pro: false, selected: [], expiresAt: null, graceEndsAt: 0 },
  { pro: true, selected: [], expiresAt: null, graceEndsAt: 0 },
  { pro: false, selected: ['c1'], expiresAt: '2026-12-20T00:00:00.000Z', graceEndsAt: 0 },
  { pro: false, selected: [], expiresAt: '2026-11-01T00:00:00.000Z', graceEndsAt: 0 }
].map((c) => {
  const kept = reminderEntitlements({
    items, members, meds, selected: c.selected, pro: c.pro, expiresAt: c.expiresAt,
    graceEndsAt: c.graceEndsAt, policy: entitlementPolicy(null), now: NOW
  })
  return { pro: c.pro, selected: c.selected, expiresAt: c.expiresAt, graceEndsAt: c.graceEndsAt, expectKeys: kept.map((k) => k.key) }
})

const policyCases = [
  null,
  { schemaVersion: 1, freeChildren: 3, freeReminders: 5, reminderGraceDays: 30 },
  { schemaVersion: 1, freeChildren: 99, freeReminders: 0, reminderGraceDays: 31 },
  { schemaVersion: 2, freeChildren: 3 }
].map((input) => ({ input, expect: entitlementPolicy(input) }))

// 6) plan-expiry notices and the "would expiry affect me" check
const proCases = [
  { expiresAt: '2026-12-20T00:00:00.000Z', affected: true, optIn: false },
  { expiresAt: '2026-12-20T00:00:00.000Z', affected: false, optIn: true },
  { expiresAt: '2026-12-20T00:00:00.000Z', affected: true, optIn: true },
  { expiresAt: 'not a date', affected: true, optIn: true },
  { expiresAt: null, affected: true, optIn: true }
].map((c) => {
  const got = proExpiryReminders(c.expiresAt, 7, entitlementPolicy(null), { affected: c.affected, optIn: c.optIn })
  return { ...c, expect: got.map((n) => ({ key: n.key, at: n.at.toISOString(), title: n.title, body: n.body, targetTab: n.extra.targetTab })) }
})

const affectedCases = [
  { members: [{ id: 'self', relation: 'شخصي' }], meds: [] },
  { members: [{ id: 'self', relation: 'شخصي' }, { id: 'c1', relation: 'طفل' }], meds: [] },
  { members: [{ id: 'self', relation: 'شخصي' }, { id: 'c1', relation: 'طفل' }, { id: 'c2', relation: 'طفلة' }], meds: [] },
  { members: [{ id: 'self', relation: 'شخصي' }, { id: 'a1', relation: 'الزوجة' }], meds: [] },
  { members: [{ id: 'self', relation: 'شخصي' }], meds: [
    { id: 'x1', memberId: 'self', hrs: 8, total: 5, taken: 0 },
    { id: 'x2', memberId: 'self', hrs: 8, total: 5, taken: 0 },
    { id: 'x3', memberId: 'self', hrs: 8, total: 5, taken: 0 }] }
].map((c) => {
  __store.set('rfq_fam_members', JSON.stringify(c.members))
  __store.set('rfq_fam_meds', JSON.stringify(c.meds))
  return { members: c.members, meds: c.meds, expect: hasAffectedSchedules(entitlementPolicy(null)) }
})

const out = {
  proNotices: proCases, affected: affectedCases,
  now: new Date(NOW).toISOString(),
  ages: ageCases, dates: dateCases, stages: stageRows, nextStage: nextStageCases,
  manualMedication: medCases, arCount: arCases, selection: selectionCases,
  members, meds, items: itemRows, entitlements: entCases, policy: policyCases,
  isPersonal: members.map((m) => ({ id: m.id, expect: isPersonalMember(m) })),
  isChild: members.map((m) => ({ id: m.id, expect: isChildMember(m) })),
  defaults: ENTITLEMENT_DEFAULTS
}
fs.mkdirSync('app/src/test/resources/family', { recursive: true })
fs.writeFileSync('app/src/test/resources/family/cases.json', JSON.stringify(out, null, 1) + '\n')
console.log('wrote cases.json', 'ages', ageCases.length, 'dates', dateCases.length, 'nextStage', nextStageCases.length,
  'manual', medCases.length, 'items', itemRows.length, 'ent', entCases.length)
