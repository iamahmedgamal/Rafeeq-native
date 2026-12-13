export const ENTITLEMENT_DEFAULTS = Object.freeze({
  schemaVersion: 1, freeChildren: 1, proMembers: 12, freeDocuments: 1, proDocuments: 40,
  documentMiB: 6, vaultMiB: 150, freeReminders: 2, proReminders: 30, reminderGraceDays: 7,
  renewalGraceHours: 48, proNoticeLeadDays: 7, proNoticeFinalDays: 1, proNoticeAtExpiry:1, proNoticeFollowUpDays: 7
})

export const ENTITLEMENT_BOUNDS = Object.freeze({
  freeChildren: [1, 3], proMembers: [4, 20], freeDocuments: [1, 3], proDocuments: [5, 50],
  documentMiB: [1, 10], vaultMiB: [10, 200], freeReminders: [2, 5], proReminders: [6, 100], reminderGraceDays: [1, 30], renewalGraceHours:[0,72],
  proNoticeLeadDays:[0,30], proNoticeFinalDays:[0,14], proNoticeAtExpiry:[0,1], proNoticeFollowUpDays:[0,30]
})

export function entitlementPolicy(value) {
  if (value?.schemaVersion !== 1) return { ...ENTITLEMENT_DEFAULTS }
  return {
    schemaVersion: 1,
    ...Object.fromEntries(Object.entries(ENTITLEMENT_BOUNDS).map(([key, [min, max]]) => {
      const number = value[key]
      return [key, Number.isInteger(number) && number >= min && number <= max ? number : ENTITLEMENT_DEFAULTS[key]]
    }))
  }
}

export const isPersonalMember = member => member?.id === 'self' || member?.relation === 'شخصي'
export const isChildMember = member => !isPersonalMember(member) &&
  (member?.role === 'child' || ['طفل', 'طفلة', 'ابن', 'ابنة'].includes(member?.relation))

export function selectionWithinLimit(records, selected, limit) {
  const ids = new Set(records.map(record => record.id))
  const chosen = [...new Set(selected)].filter(id => ids.has(id)).slice(0, limit)
  return records.length <= limit ? records.map(record => record.id) : chosen
}

// Retained paid schedules are capped by known expiry even if the app is closed or offline.
export function reminderEntitlements({ items, members, meds, selected, pro, expiresAt, graceEndsAt, policy, now = Date.now() }) {
  const free = new Set([...members.filter(isPersonalMember).map(member => member.id), ...selectionWithinLimit(members.filter(isChildMember), selected, policy.freeChildren)])
  const medicationIds = new Set(meds.filter(med => !med.stopped && (med.ongoing || Number(med.taken || 0) < Number(med.total))).filter(med => free.has(med.memberId)).slice().reverse().slice(0, policy.freeReminders).map(med => med.id))
  const expiry = Date.parse(expiresAt)
  const cutoff = Number.isFinite(expiry) ? expiry + policy.reminderGraceDays * 86400000 : Number(graceEndsAt || 0)
  return items.filter(item => {
    if (free.has(item.memberId) && (!item.medId || medicationIds.has(item.medId))) return true
    const end = item.medId ? cutoff : (Number.isFinite(expiry) ? expiry : 0)
    return (pro || item.medId) && item.at.getTime() < end && item.at.getTime() > now
  })
}
