import { escapeHtml } from './vaultCrypto.js'
import { catOf, inPeriod } from './expensesStore.js'

// Printable (save as PDF) monthly expenses report, Pro. Built on the device from the user's own rows; every value is escaped
// and numbers use Latin digits. `period` is {start,end} (end exclusive) as periodFor() returns, `previous` is the period before it.
const money = n => Number(n || 0).toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
const clean = rows => (rows || []).filter(r => r && Number.isFinite(Number(r.amount)))
const sum = rows => rows.reduce((t, r) => t + Number(r.amount), 0)
export function previousPeriod(period) {
  if (!period) return null
  const [y, m, d] = period.start.split('-').map(Number)
  const pm = m === 1 ? 12 : m - 1, py = m === 1 ? y - 1 : y
  const p = n => String(n).padStart(2, '0')
  return { start: `${py}-${p(pm)}-${p(d)}`, end: period.start }
}
export function expensesReportData(rows, period) {
  const all = clean(rows)
  const now = all.filter(r => inPeriod(r.date, period))
  const prev = all.filter(r => inPeriod(r.date, previousPeriod(period)))
  const byCat = new Map()
  for (const r of now) { const c = catOf(r.category); byCat.set(c.id, { label: c.label, total: (byCat.get(c.id)?.total || 0) + Number(r.amount) }) }
  const cats = [...byCat.values()].sort((a, b) => b.total - a.total)
  const top = [...now].sort((a, b) => Number(b.amount) - Number(a.amount)).slice(0, 5)
  return { count: now.length, total: sum(now), previousTotal: sum(prev), previousCount: prev.length, cats, top }
}
export function expensesReportHtml(rows, period) {
  const d = expensesReportData(rows, period)
  const th = (a, b) => `<tr><td>${escapeHtml(a)}</td><td>${escapeHtml(b)}</td></tr>`
  const diff = d.previousCount ? `${d.total >= d.previousTotal ? 'أعلى' : 'أقل'} من الفترة السابقة بـ ${money(Math.abs(d.total - d.previousTotal))} جنيه (السابقة: ${money(d.previousTotal)})` : 'مفيش مصروفات مسجلة في الفترة السابقة للمقارنة'
  return `<!doctype html><html dir="rtl" lang="ar"><head><meta charset="utf-8"/><title>تقرير مصروفات رفيق</title>
<style>body{font-family:Arial,sans-serif;padding:24px}table{border-collapse:collapse;width:100%;margin:12px 0}td,th{border:1px solid #cbd5e1;padding:6px 8px;text-align:right}th{background:#f1f5f9}</style></head>
<body><h2>تقرير مصروفاتي</h2><p>الفترة: ${escapeHtml(period?.start || '')} إلى ${escapeHtml(period?.end || '')} (النهاية غير شاملة)</p>
<p>عدد المصروفات: ${d.count} · الإجمالي: ${money(d.total)} جنيه</p><p>${escapeHtml(diff)}</p>
<h3>حسب الفئة</h3><table><tr><th>الفئة</th><th>الإجمالي (جنيه)</th></tr>${d.cats.map(c => th(c.label, money(c.total))).join('')}</table>
<h3>أكبر المصروفات</h3><table><tr><th>التاريخ والفئة</th><th>المبلغ (جنيه)</th></tr>${d.top.map(r => th(`${r.date} · ${catOf(r.category).label}${r.note ? ' · ' + r.note : ''}`, money(r.amount))).join('')}</table>
<p style="color:#64748b;font-size:12px">البيانات من موبايلك بس. التقرير اتجهز على جهازك ومفيش حاجة اترفعت.</p>
<button onclick="window.print()" style="padding:10px 24px;font-size:16px">طباعة / حفظ كـ PDF</button></body></html>`
}
