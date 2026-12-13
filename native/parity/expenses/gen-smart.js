// Fixture for eg.rafeeq.app.expenses.SmartExpense, generated from the vendored legacy module
// (native/parity/legacy/billCalc.mjs = src/utils/billCalc.js at 2.10.53).
// Regenerate: node native/parity/expenses/gen-smart.js
const fs = require('fs')
const path = require('path')
const { extractAmount, parseSmartExpenseText, parseAmountToken, normalizeNumberText } = require('../legacy/billCalc.mjs')

const inputs = [
  'قهوة 35',
  '35 جنيه قهوة',
  'دفعت 1,500 جنيه إيجار الشقة',
  'فاتورة الكهرباء 240.5 ج.م',
  'أوبر 85',
  'مترو 8',
  'دواء من الصيدلية 120 جم',
  'مصروفات المدرسة 2500',
  'هدية 300',
  'طلبات مطعم 210 جنيه',
  'شحن موبايل بـ 50',
  '١٢٠ جنيه خضار',
  '12,5 لبن',
  'تم خصم 75 جنيه من بطاقتك لدى كارفور',
  'EGP 400 groceries',
  'le 60 metro',
  'مبلغ 1000',
  'قهوة',
  '',
  '   ',
  '0 جنيه',
  '12.345.678 تحويل',
  'سوبرماركت 2.500',
  'صيانة سيارة 700 جنيه',
  'كشف دكتور 300 جنيه'
]

const rows = inputs.map(input => {
  const parsed = parseSmartExpenseText(input)
  return {
    input,
    normalized: normalizeNumberText(input),
    token: parseAmountToken(normalizeNumberText(input).trim()),
    amount: extractAmount(input),
    parsed: parsed && {
      amount: parsed.amount,
      category: parsed.category,
      categoryLabel: parsed.categoryLabel,
      note: parsed.note,
      raw: parsed.raw
    }
  }
})

const dest = path.join(__dirname, '..', '..', '..', 'app', 'src', 'test', 'resources', 'expenses', 'smart-cases.json')
fs.mkdirSync(path.dirname(dest), { recursive: true })
fs.writeFileSync(dest, JSON.stringify({ rows }, null, 1))
console.log('wrote', dest, rows.length, 'cases;', rows.filter(r => r.parsed).length, 'parsed')
