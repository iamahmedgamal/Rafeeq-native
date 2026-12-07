export const FAMILY_ROLES = {
  husband: { label: 'الزوج', canAdmin: true, canLogMed: true },
  wife: { label: 'الزوجة', canAdmin: true, canLogMed: true },
  parent: { label: 'ولي أمر', canAdmin: true, canLogMed: true },
  caregiver: { label: 'مرافق / جليسة (صلاحية محدودة)', canAdmin: false, canLogMed: true }
}

export function canManageFamily(role) {
  return !!FAMILY_ROLES[role]?.canAdmin
}

export function isInviteValid(invite, nowMs = Date.now()) {
  if (!invite || invite.used || invite.revoked) return { ok: false, reason: 'الدعوة مستخدمة أو ملغاة' }
  if (!invite.expiresAt || new Date(invite.expiresAt).getTime() <= nowMs) {
    return { ok: false, reason: 'انتهت صلاحية كود الدعوة' }
  }
  return { ok: true }
}

export function checkDuplicateAdministration(logs = [], childId, medId, minIntervalMinutes = 120, nowMs = Date.now()) {
  const recent = (Array.isArray(logs) ? logs : [])
    .filter(l => l && l.childId === childId && l.medId === medId && l.administeredAt)
    .sort((a, b) => new Date(b.administeredAt).getTime() - new Date(a.administeredAt).getTime())[0]

  if (!recent) return { duplicate: false, lastLog: null, minutesAgo: null }

  const diffMin = Math.floor((nowMs - new Date(recent.administeredAt).getTime()) / 60000)
  if (diffMin >= 0 && diffMin < minIntervalMinutes) {
    return { duplicate: true, lastLog: recent, minutesAgo: diffMin }
  }
  return { duplicate: false, lastLog: recent, minutesAgo: diffMin }
}
