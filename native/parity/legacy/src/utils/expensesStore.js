// icon is a lucide-react component name, so it looks the same on every device (no emoji fonts needed).
// Manual expense log for the standalone "مصروفاتك" section. Local only: nothing here talks to a server.
import { parseAmount } from './budgetTotals.js'

export const EXPENSES_KEY = 'rfq_expenses_v1'
export const EXPENSES_SETTINGS_KEY = 'rfq_expenses_settings_v1'
export const EXPENSES_TZ = 'Africa/Cairo'
export const MAX_AMOUNT = 10000000

export const EXPENSE_CATS = [
  { id: 'food', label: 'أكل وشرب', icon: 'Utensils' },
  { id: 'transport', label: 'مواصلات', icon: 'Bus' },
  { id: 'shopping', label: 'تسوق', icon: 'ShoppingBag' },
  { id: 'home', label: 'البيت', icon: 'Home' },
  { id: 'health', label: 'صحة', icon: 'Pill' },
  { id: 'kids', label: 'الأولاد', icon: 'Baby' },
  { id: 'fun', label: 'خروج وترفيه', icon: 'PartyPopper' },
  { id: 'other', label: 'أخرى', icon: 'Package' }
]
const CAT_IDS = new Set(EXPENSE_CATS.map(c => c.id))
export const catOf = id => EXPENSE_CATS.find(c => c.id === id) || EXPENSE_CATS[EXPENSE_CATS.length - 1]

const cents = n => Math.round(n * 100) / 100
const pad = n => String(n).padStart(2, '0')
const KEY_RE = /^(\d{4})-(\d{2})-(\d{2})$/

/** Today's date in Cairo as yyyy-mm-dd. */
export function cairoDateKey(date = new Date()) {
  const d = date instanceof Date ? date : new Date(date)
  if (!Number.isFinite(d.getTime())) return ''
  const p = new Intl.DateTimeFormat('en-CA', { timeZone: EXPENSES_TZ, year: 'numeric', month: '2-digit', day: '2-digit' }).formatToParts(d)
  const g = t => p.find(x => x.type === t).value
  return `${g('year')}-${g('month')}-${g('day')}`
}

export function isDateKey(key) {
  const m = KEY_RE.exec(String(key || ''))
  if (!m) return false
  const d = new Date(Date.UTC(+m[1], +m[2] - 1, +m[3]))
  return d.getUTCFullYear() === +m[1] && d.getUTCMonth() === +m[2] - 1 && d.getUTCDate() === +m[3]
}

/** Month start day is limited to 1..28 so it exists in every month. */
export function clampStartDay(value) {
  const n = Math.floor(Number(value))
  return Number.isFinite(n) ? Math.min(28, Math.max(1, n)) : 1
}

/** The period [start, end) that contains todayKey. end is the next period's first day. */
export function periodFor(todayKey, startDay = 1) {
  if (!isDateKey(todayKey)) return null
  const sd = clampStartDay(startDay)
  let y = +todayKey.slice(0, 4), m = +todayKey.slice(5, 7)
  const d = +todayKey.slice(8, 10)
  if (d < sd) { m -= 1; if (m === 0) { m = 12; y -= 1 } }
  let ey = y, em = m + 1
  if (em === 13) { em = 1; ey += 1 }
  return { start: `${y}-${pad(m)}-${pad(sd)}`, end: `${ey}-${pad(em)}-${pad(sd)}`, startDay: sd }
}

export function inPeriod(dateKey, period) {
  return !!period && isDateKey(dateKey) && dateKey >= period.start && dateKey < period.end
}

/** Validate one new entry. Returns {ok, entry} or {ok:false, error}. */
export function makeExpense({ amount, category, note, date } = {}, now = new Date()) {
  const value = parseAmount(typeof amount === 'string' ? amount : Number(amount))
  if (!Number.isFinite(value) || value <= 0) return { ok: false, error: 'amount' }
  if (value > MAX_AMOUNT) return { ok: false, error: 'amount_too_large' }
  const day = date && isDateKey(date) ? date : cairoDateKey(now)
  if (!day) return { ok: false, error: 'date' }
  return {
    ok: true,
    entry: {
      id: 'ex_' + now.getTime().toString(36) + Math.random().toString(36).slice(2, 6),
      amount: cents(value),
      category: CAT_IDS.has(category) ? category : 'other',
      note: String(note || '').trim().slice(0, 80),
      date: day,
      createdAt: now.getTime()
    }
  }
}

function clean(rows) {
  if (!Array.isArray(rows)) return []
  return rows.filter(r => r && typeof r.id === 'string' && Number.isFinite(r.amount) && r.amount > 0 && isDateKey(r.date))
}

/** Edit one saved entry. Keeps id and createdAt; an invalid date keeps the entry's own date (never jumps to today). Returns {ok, rows} or {ok:false, error}. */
export function updateExpense(rows, id, { amount, category, note, date } = {}) {
  const list = clean(rows)
  const idx = list.findIndex(r => r.id === id)
  if (idx < 0) return { ok: false, error: 'missing' }
  const value = parseAmount(typeof amount === 'string' ? amount : Number(amount))
  if (!Number.isFinite(value) || value <= 0) return { ok: false, error: 'amount' }
  if (value > MAX_AMOUNT) return { ok: false, error: 'amount_too_large' }
  const day = date && isDateKey(date) ? date : list[idx].date
  return {
    ok: true,
    rows: list.map((r, i) => i === idx ? {
      ...r,
      amount: cents(value),
      category: CAT_IDS.has(category) ? category : 'other',
      note: String(note || '').trim().slice(0, 80),
      date: day
    } : r)
  }
}

const store = storage => storage || (typeof localStorage !== 'undefined' ? localStorage : null)

export const LEGACY_EXPENSES_KEY = 'rfq_smart_expenses'
export const LEGACY_MIGRATED_KEY = 'rfq_expenses_merged_v1'
export const EXPENSES_CHANGED_EVENT = 'rfq-expenses-changed'
const LEGACY_CATS = { food: 'food', transit: 'transport', health: 'health', bills: 'home', schools: 'kids', other: 'other' }

/** One-time merge of the old Bills-screen log (rfq_smart_expenses) into the Expenses store. The old key is left untouched as a backup. */
export function migrateLegacyExpenses(storage) {
  const st = store(storage)
  if (!st) return 0
  try {
    if (st.getItem(LEGACY_MIGRATED_KEY)) return 0
    const legacy = JSON.parse(st.getItem(LEGACY_EXPENSES_KEY) || '[]')
    let current = []
    try { current = clean(JSON.parse(st.getItem(EXPENSES_KEY) || '[]')) } catch { current = [] }
    const seen = new Set(current.map(r => r.id))
    const added = []
    for (const old of Array.isArray(legacy) ? legacy : []) {
      const amount = parseAmount(old?.amount)
      if (!old || !Number.isFinite(amount) || amount <= 0 || amount > MAX_AMOUNT) continue
      const stamp = Number((String(old.id || '').match(/^exp_(\d{10,})/) || [])[1]) || Number(old.createdAt) || 0
      const date = isDateKey(old.date) ? old.date : (stamp ? cairoDateKey(new Date(stamp)) : '')
      if (!date) continue
      const id = 'lg_' + String(old.id || stamp || added.length)
      if (seen.has(id)) continue
      seen.add(id)
      added.push({
        id, amount: cents(amount), category: LEGACY_CATS[old.category] || 'other',
        note: String(old.note || '').trim().slice(0, 80), date, createdAt: stamp || Date.now(),
        ...(old.kind === 'income' ? { kind: 'income' } : {}),
        ...(old.categoryLabel ? { categoryLabel: String(old.categoryLabel).slice(0, 40) } : {})
      })
    }
    st.setItem(EXPENSES_KEY, JSON.stringify([...current, ...added]))
    st.setItem(LEGACY_MIGRATED_KEY, '1')
    return added.length
  } catch { return 0 }
}

export function loadExpenses(storage) {
  migrateLegacyExpenses(storage)
  try { return clean(JSON.parse(store(storage)?.getItem(EXPENSES_KEY) || '[]')) } catch { return [] }
}
export function saveExpenses(rows, storage) {
  try {
    store(storage)?.setItem(EXPENSES_KEY, JSON.stringify(clean(rows)))
    if (typeof window !== 'undefined' && window.dispatchEvent) window.dispatchEvent(new Event(EXPENSES_CHANGED_EVENT))
    return true
  } catch { return false }
}
export function loadStartDay(storage) {
  try { return clampStartDay(JSON.parse(store(storage)?.getItem(EXPENSES_SETTINGS_KEY) || '{}')?.startDay ?? 1) } catch { return 1 }
}
export function saveStartDay(day, storage) {
  try { store(storage)?.setItem(EXPENSES_SETTINGS_KEY, JSON.stringify({ startDay: clampStartDay(day) })); return true } catch { return false }
}

/** Newest first: by date, then by time added. */
export function sortExpenses(rows) {
  return [...rows].sort((a, b) => (a.date === b.date ? (b.createdAt || 0) - (a.createdAt || 0) : a.date < b.date ? 1 : -1))
}

export function summarize(rows, period, todayKey) {
  const list = clean(rows).filter(r => r.kind !== 'income' && inPeriod(r.date, period))
  const byCat = new Map()
  let spent = 0, today = 0
  for (const r of list) {
    spent = cents(spent + r.amount)
    if (r.date === todayKey) today = cents(today + r.amount)
    const id = CAT_IDS.has(r.category) ? r.category : 'other'
    byCat.set(id, cents((byCat.get(id) || 0) + r.amount))
  }
  const cats = [...byCat.entries()].map(([id, total]) => ({ id, total })).sort((a, b) => b.total - a.total)
  return { spent, today, count: list.length, cats, rows: sortExpenses(list) }
}

/** One format everywhere: 1,400.50 and 120.00 (always two decimals, Latin digits). */
export function fmtMoney(n) {
  return (Number(n) || 0).toLocaleString('en-US', { maximumFractionDigits: 2, minimumFractionDigits: 2 })
}

const MONTHS = ['يناير', 'فبراير', 'مارس', 'أبريل', 'مايو', 'يونيو', 'يوليو', 'أغسطس', 'سبتمبر', 'أكتوبر', 'نوفمبر', 'ديسمبر']
/** "5 نوفمبر" for a yyyy-mm-dd key. */
export function fmtDay(key) {
  return isDateKey(key) ? `${+key.slice(8, 10)} ${MONTHS[+key.slice(5, 7) - 1]}` : ''
}

/** Strings the Android expenses widget shows. The widget zeroes itself after expPeriodEnd, because entries can only be added inside the app. */
export function expensesWidgetData(storage, now = new Date()) {
  const startDay = loadStartDay(storage)
  const todayKey = cairoDateKey(now)
  const period = periodFor(todayKey, startDay)
  if (!period) return {}
  const s = summarize(loadExpenses(storage), period, todayKey)
  return {
    expTitle: '💸 مصروفاتك',
    expMain: `${fmtMoney(s.spent)} ج.م`,
    expSub: s.count ? `من ${fmtDay(period.start)} · ${s.count} عملية` : `من ${fmtDay(period.start)} · لسه مفيش مصروفات`,
    expToday: `النهارده ${fmtMoney(s.today)} ج.م`,
    expPeriodEnd: period.end,
    expPeriodStart: period.start,
    expSpentNum: String(s.spent),
    expTodayNum: String(s.today),
    expStartDay: String(period.startDay)
  }
}
