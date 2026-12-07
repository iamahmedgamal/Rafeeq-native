/** Deterministic, defensive totals shared by the household budget UI. */
const ARABIC_DIGITS = '٠١٢٣٤٥٦٧٨٩'
// Accepts numbers and typed strings such as "1,200", "١٢٠٠" or "12٫5". Anything else is NaN, never a guess.
export function parseAmount(value) {
  if (typeof value === 'number') return value
  if (typeof value !== 'string') return NaN
  const text = value.trim().replace(/[٠-٩]/g, char => String(ARABIC_DIGITS.indexOf(char))).replace(/[٬,\s]/g, '').replace('٫', '.')
  return /^\d+(\.\d+)?$/.test(text) ? Number(text) : NaN
}
const cents = value => Math.round(value * 100) / 100
export function sumSmartExpenses(expenses = []) {
  if (!Array.isArray(expenses)) return 0
  return expenses.reduce((sum, item) => {
    const amount = parseAmount(item?.amount)
    return Number.isFinite(amount) && amount > 0 ? cents(sum + amount) : sum
  }, 0)
}

/** Supports the current transit logger schema and the legacy fare field. */
export function sumTransitExpenses(entries = []) {
  if (!Array.isArray(entries)) return 0
  return entries.reduce((sum, entry) => {
    const amount = parseAmount(entry?.cost ?? entry?.fare)
    return Number.isFinite(amount) && amount > 0 ? cents(sum + amount) : sum
  }, 0)
}

export function budgetPeriod(date = new Date()) {
  const value = date instanceof Date ? date : new Date(date)
  if (!Number.isFinite(value.getTime())) return ''
  const parts = new Intl.DateTimeFormat('en-CA', {timeZone:'Africa/Cairo',year:'numeric',month:'2-digit'}).formatToParts(value)
  return `${parts.find(part=>part.type==='year').value}-${parts.find(part=>part.type==='month').value}`
}

export function monthBudget(entries, trips, month) {
  const rows = (Array.isArray(entries)?entries:[]).filter(item=>typeof item?.date==='string'&&item.date.slice(0,7)===month)
  const incomes = rows.filter(item=>item.kind==='income')
  const expenses = rows.filter(item=>item.kind!=='income')
  const transit = (Array.isArray(trips)?trips:[]).filter(item=>item?.at&&budgetPeriod(item.at)===month)
  const transitTotal = sumTransitExpenses(transit)
  return { rows, spending:cents(sumSmartExpenses(expenses)+transitTotal), income:sumSmartExpenses(incomes), transit:transitTotal }
}
