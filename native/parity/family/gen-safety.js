// Fixture for the household safety rules (utils/familySafety.js 2.10.53): roles, invite validity, and the
// duplicate-dose check that stands between a parent and a second dose of the same medicine.
// Run: node native/parity/family/gen-safety.js
const fs = require('fs')
const path = require('path')
const { pathToFileURL } = require('url')

const SRC = path.join(__dirname, '../legacy/familySafety.mjs')
const OUT = path.join(__dirname, '../../../app/src/test/resources/family/safety.json')

const NOW = 1796000000000 // fixed instant, so the fixture never moves
const at = minutesAgo => new Date(NOW - minutesAgo * 60000).toISOString()

async function main() {
  const m = await import(pathToFileURL(SRC).href)
  const roles = Object.entries(m.FAMILY_ROLES).map(([id, v]) => ({ id, label: v.label, canAdmin: !!v.canAdmin, canLogMed: !!v.canLogMed }))

  const canManage = [['husband'], ['wife'], ['parent'], ['caregiver'], ['nope'], [null], ['']].map(([role]) => ({
    role, ok: m.canManageFamily(role)
  }))

  const invites = [
    { name: 'fresh', invite: { expiresAt: new Date(NOW + 3600000).toISOString() } },
    { name: 'expired', invite: { expiresAt: new Date(NOW - 1).toISOString() } },
    { name: 'exactlyNow', invite: { expiresAt: new Date(NOW).toISOString() } },
    { name: 'used', invite: { used: true, expiresAt: new Date(NOW + 3600000).toISOString() } },
    { name: 'revoked', invite: { revoked: true, expiresAt: new Date(NOW + 3600000).toISOString() } },
    { name: 'noExpiry', invite: {} },
    { name: 'missing', invite: null }
  ].map(c => {
    const r = m.isInviteValid(c.invite, NOW)
    return { name: c.name, invite: c.invite, ok: r.ok, reason: r.reason == null ? null : r.reason }
  })

  const logs = [
    { id: 'l1', childId: 'c1', medId: 'm1', administeredAt: at(30) },
    { id: 'l2', childId: 'c1', medId: 'm1', administeredAt: at(300) },
    { id: 'l3', childId: 'c2', medId: 'm1', administeredAt: at(10) },
    { id: 'l4', childId: 'c1', medId: 'm2', administeredAt: at(10) }
  ]
  const duplicates = [
    { name: 'recentSameChildSameMed', childId: 'c1', medId: 'm1', min: 120, logs },
    { name: 'outsideWindow', childId: 'c1', medId: 'm1', min: 20, logs },
    { name: 'otherChild', childId: 'c2', medId: 'm1', min: 120, logs },
    { name: 'otherMed', childId: 'c1', medId: 'm2', min: 120, logs },
    { name: 'noLogs', childId: 'c1', medId: 'm1', min: 120, logs: [] },
    { name: 'noLogForChild', childId: 'c9', medId: 'm1', min: 120, logs },
    { name: 'futureEntry', childId: 'c3', medId: 'm1', min: 120, logs: [{ id: 'l5', childId: 'c3', medId: 'm1', administeredAt: at(-5) }] }
  ].map(c => {
    const r = m.checkDuplicateAdministration(c.logs, c.childId, c.medId, c.min, NOW)
    return { name: c.name, childId: c.childId, medId: c.medId, min: c.min, logs: c.logs, duplicate: r.duplicate, lastId: r.lastLog ? r.lastLog.id : null, minutesAgo: r.minutesAgo }
  })

  fs.writeFileSync(OUT, JSON.stringify({ now: NOW, roles, canManage, invites, logs, duplicates }, null, 1), 'utf8')
  console.log('safety fixture: ' + roles.length + ' roles, ' + invites.length + ' invites, ' + duplicates.length + ' duplicate cases')
  console.log('duplicates: ' + duplicates.map(d => d.name + '=' + (d.duplicate ? 'dup@' + d.minutesAgo : 'ok')).join(' '))
}

main().catch(e => { console.error(e); process.exit(1) })
