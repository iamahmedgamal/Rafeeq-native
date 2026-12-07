// Egyptian date order everywhere: day / month / year, whatever the phone language is.
const ISO_DATE = /(?<![\d-])(\d{4})-(\d{2})-(\d{2})(?![\dT])/g

export function dmy(value) {
  if (value === null || value === undefined) return value
  if (typeof value !== 'string') return value
  return value.replace(ISO_DATE, '$3/$2/$1')
}

export function isoToDmy(iso) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(iso || ''))
  return m ? `${m[3]}/${m[2]}/${m[1]}` : ''
}

// Accepts d/m/yyyy typed with / . or -, returns yyyy-mm-dd for a real calendar day, else ''.
export function dmyToIso(text) {
  const m = /^(\d{1,2})[/.\-](\d{1,2})[/.\-](\d{4})$/.exec(String(text || '').trim())
  if (!m) return ''
  const d = +m[1], mo = +m[2], y = +m[3]
  const date = new Date(Date.UTC(y, mo - 1, d))
  if (date.getUTCFullYear() !== y || date.getUTCMonth() !== mo - 1 || date.getUTCDate() !== d) return ''
  return `${String(y).padStart(4, '0')}-${String(mo).padStart(2, '0')}-${String(d).padStart(2, '0')}`
}

// Live masking while typing: digits only, slashes added after day and month.
export function maskDmy(raw) {
  const digits = String(raw || '').replace(/\D/g, '').slice(0, 8)
  if (digits.length <= 2) return digits
  if (digits.length <= 4) return `${digits.slice(0, 2)}/${digits.slice(2)}`
  return `${digits.slice(0, 2)}/${digits.slice(2, 4)}/${digits.slice(4)}`
}

// Display a specific moment as dd/mm/yyyy (Cairo time), optionally followed by the time.
export function dmyTime(value, { time = true, year = true } = {}) {
  if (value === null || value === undefined || value === '') return ''
  const d = value instanceof Date ? value : new Date(value)
  if (!Number.isFinite(d.getTime())) return ''
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-GB', { timeZone: 'Africa/Cairo', day: '2-digit', month: '2-digit', year: 'numeric' }).formatToParts(d).map(p => [p.type, p.value]))
  const date = `${parts.day}/${parts.month}${year ? '/' + parts.year : ''}`
  if (!time) return date
  return `${date} ${d.toLocaleTimeString('ar-EG-u-nu-latn', { timeZone: 'Africa/Cairo', hour: 'numeric', minute: '2-digit' })}`
}

// Weekday name in Arabic for a moment, Cairo time.
export function weekdayAr(value = new Date()) {
  const d = value instanceof Date ? value : new Date(value)
  if (!Number.isFinite(d.getTime())) return ''
  return new Intl.DateTimeFormat('ar-EG-u-nu-latn', { timeZone: 'Africa/Cairo', weekday: 'long' }).format(d)
}

// Arabic Hijri month names (1-12), the exact spellings Ahmed approved — the same list the prayer widget uses.
export const HIJRI_MONTHS_AR = ['محرم', 'صفر', 'ربيع الأول', 'ربيع الآخر', 'جمادى الأولى', 'جمادى الآخرة', 'رجب', 'شعبان', 'رمضان', 'شوال', 'ذو القعدة', 'ذو الحجة']

// Aladhan "DD-MM-YYYY" Hijri string → «23 جمادى الآخرة 1448». Passes the input through when unparseable.
export function hijriApiToWords(str = '') {
  const m = /^(\d{1,2})-(\d{1,2})-(\d{4})$/.exec(String(str || '').trim())
  if (!m) return String(str || '')
  const name = HIJRI_MONTHS_AR[Number(m[2]) - 1]
  return name ? `${Number(m[1])} ${name} ${m[3]}` : String(str || '')
}

// Hijri date in words with Latin digits, no era suffix (Umm al-Qura calendar from the device, may differ by a day from the Egyptian sighting).
export function hijriWords(value = new Date()) {
  const d = value instanceof Date ? value : new Date(value)
  if (!Number.isFinite(d.getTime())) return ''
  try { return new Intl.DateTimeFormat('ar-EG-u-ca-islamic-umalqura-nu-latn', { timeZone: 'Africa/Cairo', day: 'numeric', month: 'long', year: 'numeric' }).format(d).replace(/\s*هـ\s*$/, '') } catch { return '' }
}

// One countdown format for home and the prayer tab: «متبقي 39 د», «متبقي 2 س و 12 د», «متبقي 3 س».
export function remainingAr(totalMinutes){
  const t=Math.max(0,Math.floor(Number(totalMinutes)||0))
  const h=Math.floor(t/60),m=t%60
  if(!h)return `متبقي ${m} د`
  return m?`متبقي ${h} س و ${m} د`:`متبقي ${h} س`
}
