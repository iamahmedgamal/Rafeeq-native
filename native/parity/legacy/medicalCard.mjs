// Emergency medical card: plain text built on the phone, shown as a QR. Nothing is uploaded.
// Expiry is a stamp inside the text plus the app hiding the QR after the time. A scanner can still read a saved photo.
export const MEDICAL_FIELDS = [
  ['bloodType', 'فصيلة الدم', 12],
  ['allergies', 'الحساسية', 200],
  ['conditions', 'أمراض مزمنة', 200],
  ['medicines', 'أدوية مستمرة', 200],
  ['contactName', 'اسم شخص للطوارئ', 60],
  ['contactPhone', 'رقم الطوارئ', 20]
]
export const MEDICAL_DURATIONS = [[1, 'ساعة'], [24, '24 ساعة'], [168, '7 أيام']]
const clean = (value, max) => String(value ?? '').replace(/[\u0000-\u001f]+/g, ' ').replace(/\s+/g, ' ').trim().slice(0, max)
export function normalizeMedicalCard(raw) {
  const out = {}
  for (const [key, , max] of MEDICAL_FIELDS) out[key] = clean(raw?.[key], max)
  return out
}
export const hasMedicalData = card => MEDICAL_FIELDS.some(([key]) => normalizeMedicalCard(card)[key])
const two = n => String(n).padStart(2, '0')
export function formatExpiry(ms) {
  const d = new Date(ms)
  return `${two(d.getDate())}/${two(d.getMonth() + 1)}/${d.getFullYear()} ${two(d.getHours())}:${two(d.getMinutes())}`
}
export function buildMedicalQr(name, rawCard, hours, now = Date.now()) {
  const card = normalizeMedicalCard(rawCard)
  const h = MEDICAL_DURATIONS.some(([v]) => v === hours) ? hours : 1
  if (!hasMedicalData(card)) return null
  const expiresAt = now + h * 3600000
  const lines = ['بطاقة طوارئ طبية - رفيق', 'الاسم: ' + (clean(name, 60) || '-')]
  for (const [key, label] of MEDICAL_FIELDS) if (card[key]) lines.push(label + ': ' + card[key])
  lines.push('صالحة حتى: ' + formatExpiry(expiresAt))
  return { text: lines.join('\n'), expiresAt }
}
export const isMedicalQrExpired = (expiresAt, now = Date.now()) => !Number.isFinite(expiresAt) || now >= expiresAt
