// Fixture for eg.rafeeq.app.expenses.CustomCategories.add, mirroring BudgetPanel.jsx:79-88.
// The legacy adder is inline in the component, so the expected values are re-derived from its
// own expressions here (same rule set: trim, 30-char cap, reject blank / 21st / duplicate).
// Regenerate: node native/parity/expenses/gen-custom-cats.js
const fs = require('fs')
const path = require('path')

const BUILTIN = ['أكل وطلبات وسوبرماركت', 'مواصلات وبنزين وسيارة', 'صحة وأدوية ودكتور', 'فواتير وبيت وإنترنت', 'مدارس ودروس وأولاد', 'مصروفات متنوعة وتحويلات']

const add = (items, raw, builtin = BUILTIN) => {
  const label = String(raw || '').trim().slice(0, 30)
  if (!label || items.length >= 20 || [...builtin, ...items.map(i => i.label)].some(l => l === label)) return { ok: false, items }
  return { ok: true, items: [...items, { label }] }
}

const cat = (id, label) => ({ id, label })
const base = [cat('custom_1', 'بنزين العربية'), cat('custom_2', 'دروس العيال')]

const cases = [
  { name: 'add-new', items: base, raw: '  مكتبة  ' },
  { name: 'add-empty', items: base, raw: '   ' },
  { name: 'add-duplicate-custom', items: base, raw: 'بنزين العربية' },
  { name: 'add-duplicate-builtin', items: base, raw: 'مواصلات وبنزين وسيارة' },
  { name: 'add-long', items: base, raw: 'تصنيف طويل جدا جدا جدا جدا جدا جدا جدا' },
  { name: 'add-at-cap', items: Array.from({ length: 20 }, (_, i) => cat('custom_' + (i + 1), 'تصنيف ' + (i + 1))), raw: 'واحد زيادة' },
  { name: 'add-on-empty', items: [], raw: 'أول تصنيف' }
].map(c => ({ name: c.name, items: c.items, raw: c.raw, expected: add(c.items, c.raw) }))

const dest = path.join(__dirname, '..', '..', '..', 'app', 'src', 'test', 'resources', 'expenses', 'custom-cats.json')
fs.mkdirSync(path.dirname(dest), { recursive: true })
fs.writeFileSync(dest, JSON.stringify({ builtin: BUILTIN, cases }, null, 1))
console.log('wrote', dest, cases.length, 'cases')
