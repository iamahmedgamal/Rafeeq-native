import { csvCell } from './csvCell.js'
import { catOf } from './expensesStore.js'

// CSV of the user's expenses, built on the device. Latin digits, UTF-8 BOM so Excel reads Arabic.
export function expensesToCsv(rows = []) {
  const head = ['date', 'category', 'amount_egp', 'note'].map(csvCell).join(',')
  const body = [...rows]
    .filter(r => r && Number.isFinite(Number(r.amount)))
    .sort((a, b) => String(a.date).localeCompare(String(b.date)) || (a.createdAt || 0) - (b.createdAt || 0))
    .map(r => [csvCell(r.date), csvCell(catOf(r.category).label), Number(r.amount).toFixed(2), csvCell(r.note || '')].join(','))
  return '\uFEFF' + [head, ...body].join('\r\n') + '\r\n'
}
