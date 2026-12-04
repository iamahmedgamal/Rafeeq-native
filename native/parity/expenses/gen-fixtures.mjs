#!/usr/bin/env node
// Lane E (Vault and money) parity fixtures: the expenses/budget logic.
// Writes out/js.json (legacy expectations) and generated/ExpensesCases.kt (the same inputs).
// ExpensesParityMain.kt computes the same ids from the Kotlin port; compare.mjs diffs them.

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
// The modules under test are vendored beside this harness (native/parity/legacy) so the project
// tree can rerun the comparison without the full legacy repo. Point RAFEEQ_LEGACY_ROOT at a legacy
// checkout to compare against the live source instead.
const repo = path.resolve(here, '../../..')
const legacyRoot = process.env.RAFEEQ_LEGACY_ROOT ? path.resolve(process.env.RAFEEQ_LEGACY_ROOT) : repo
const outDir = path.join(here, 'out')
// The generated case literals live in the test source set so Gradle compiles them with the tests.
const genDir = path.resolve(repo, 'app/src/test/java/parity/expenses')
fs.mkdirSync(outDir, { recursive: true })
fs.mkdirSync(genDir, { recursive: true })

class MemStorage {
  constructor(seed = {}) { this.m = new Map(Object.entries(seed)) }
  getItem(k) { return this.m.has(k) ? this.m.get(k) : null }
  setItem(k, v) { this.m.set(k, String(v)) }
  removeItem(k) { this.m.delete(k) }
  clear() { this.m.clear() }
}

const mod = rel => import(pathToFileURL(path.join(legacyRoot, rel)).href)
const bt = await mod('src/utils/budgetTotals.js')
const st = await mod('src/utils/expensesStore.js')
const csv = await mod('src/utils/expensesCsv.js')
const cell = await mod('src/utils/csvCell.js')
const rep = await mod('src/utils/expensesReport.js')

const cases = []
const js = {}
const add = (family, inputs, value) => {
  const id = `${family}#${cases.filter(c => c.family === family).length}`
  cases.push({ family, id, inputs: inputs.map(x => (x === null || x === undefined ? '' : String(x))) })
  js[id] = value === null || value === undefined ? 'null' : String(value)
}

const rowsSig = rows => rows.map(r => `${r.id}:${r.amount}:${r.category}:${r.note}:${r.date}`).join(';')
const iso = s => Date.parse(s)

// ---------------------------------------------------------------- parseAmount / sums
const amountInputs = ['1,200', '١٢٠٠', '12٫5', '  50 ', '1 200', '12.5.5', '-5', '+5', '0', 'abc', '', '1,234.56',
  '١٢٣٤٫٥٦', '.5', '5.', '1e3', '١٢٣abc']
for (const v of amountInputs) add('parseAmount', [v], String(bt.parseAmount(v)))
for (const v of [0, 5, 5.5, -3, 1e7]) add('parseAmount', ['#' + v], String(bt.parseAmount(v)))

const sumSets = [
  [{ amount: '1,200' }, { amount: 300.456 }, { amount: 'abc' }, { amount: -5 }, { amount: '٠٫١٠' }],
  [],
  [{ amount: 0.005 }, { amount: 0.005 }]
]
for (const rows of sumSets) add('sumSmartExpenses', [JSON.stringify(rows)], String(bt.sumSmartExpenses(rows)))
const transitSets = [
  [{ cost: 5 }, { fare: '12.5' }, { cost: 'abc' }],
  [{ fare: '٢٠' }],
  []
]
for (const rows of transitSets) add('sumTransitExpenses', [JSON.stringify(rows)], String(bt.sumTransitExpenses(rows)))

for (const now of ['2026-12-04T21:30:00Z', '2026-12-31T22:30:00Z', '2026-01-01T00:30:00Z', '2026-06-15T12:00:00Z']) {
  add('budgetPeriod', [iso(now)], bt.budgetPeriod(new Date(now)))
}
const monthBudgets = [
  {
    entries: [{ date: '2026-12-01', amount: '100', kind: 'expense' }, { date: '2026-12-15', amount: '50.5' },
      { date: '2026-12-20', amount: '900', kind: 'income' }, { date: '2026-11-30', amount: '77' }],
    trips: [{ at: '2026-12-02T10:00:00Z', cost: 12 }, { at: '2026-11-02T10:00:00Z', cost: 30 }, { at: '2026-12-03T10:00:00Z', fare: '8.5' }],
    month: '2026-12'
  },
  { entries: [], trips: [], month: '2026-12' }
]
for (const m of monthBudgets) {
  const got = bt.monthBudget(m.entries, m.trips, m.month)
  add('monthBudget', [JSON.stringify(m.entries), JSON.stringify(m.trips), m.month],
    `${got.spending}|${got.income}|${got.transit}|${got.rows.length}`)
}

// ---------------------------------------------------------------- date keys and periods
for (const now of ['2026-12-04T21:30:00Z', '2026-12-04T22:30:00Z', '2026-03-01T00:00:00Z']) {
  add('cairoDateKey', [iso(now)], st.cairoDateKey(new Date(now)))
}
for (const key of ['2026-12-04', '2026-2-4', '2026-02-30', '2026-13-01', '', 'x', '2026-02-29']) {
  add('isDateKey', [key], String(st.isDateKey(key)))
}
for (const v of [1, 0, 28, 29, 31, -3, '5', 'abc', 3.9, null]) {
  add('clampStartDay', [v === null ? '' : String(v)], String(st.clampStartDay(v)))
}
const periodCases = [
  ['2026-12-04', 1], ['2026-12-04', 5], ['2026-12-01', 5], ['2026-12-31', 5],
  ['2026-01-03', 5], ['2026-01-03', 28], ['2026-03-01', 28], ['bad', 5]
]
for (const [key, sd] of periodCases) {
  const p = st.periodFor(key, sd)
  add('periodFor', [key, sd], p ? `${p.start}|${p.end}|${p.startDay}` : null)
  add('inPeriod', [key, sd], String(st.inPeriod(key, p)))
}
const inPeriodCases = [
  ['2026-12-05', '2026-12-05', '2026-01-05'], ['2026-12-04', '2026-12-05', '2026-01-05'],
  ['2026-01-05', '2026-12-05', '2026-01-05'], ['bad', '2026-12-05', '2026-01-05']
]
for (const [key, start, end] of inPeriodCases) {
  add('inPeriodRaw', [key, start, end], String(st.inPeriod(key, { start, end, startDay: 5 })))
}

// ---------------------------------------------------------------- make / update / sort
const makeCases = [
  [{ amount: '120', category: 'food', note: ' غدا ', date: '2026-12-03' }, '2026-12-04T21:30:00Z'],
  [{ amount: 0, category: 'food', note: '', date: '' }, '2026-12-04T21:30:00Z'],
  [{ amount: 20000000, category: 'food', note: '', date: '' }, '2026-12-04T21:30:00Z'],
  [{ amount: '12.345', category: 'unknown', note: 'x'.repeat(100), date: '2026-02-30' }, '2026-12-04T21:30:00Z'],
  [{ amount: 'abc', category: 'food', note: '', date: '' }, '2026-12-04T21:30:00Z']
]
for (const [input, now] of makeCases) {
  const got = st.makeExpense(input, new Date(now))
  add('makeExpense', [JSON.stringify(input), iso(now)],
    got.ok ? `ok||${got.entry.amount}:${got.entry.category}:${got.entry.note}:${got.entry.date}:${got.entry.createdAt}` : `fail|${got.error}|`)
}
const baseRows = [
  { id: 'a', amount: 100, category: 'food', note: 'n1', date: '2026-12-01', createdAt: 1000 },
  { id: 'b', amount: 50, category: 'transport', note: '', date: '2026-12-02', createdAt: 2000 },
  { id: 'bad', amount: -1, category: 'food', note: '', date: '2026-12-02', createdAt: 2000 }
]
const updateCases = [
  ['a', { amount: '70.555', category: 'home', note: ' new ', date: '2026-12-03' }],
  ['a', { amount: '70', category: 'home', note: '', date: 'bad-date' }],
  ['missing', { amount: 5, category: 'food', note: '', date: '' }],
  ['b', { amount: 0, category: 'food', note: '', date: '' }],
  ['b', { amount: 99999999, category: 'food', note: '', date: '' }]
]
for (const [id, patch] of updateCases) {
  const got = st.updateExpense(baseRows, id, patch)
  add('updateExpense', [JSON.stringify(baseRows), id, JSON.stringify(patch)],
    got.ok ? `ok||${rowsSig(got.rows)}` : `fail|${got.error}|`)
}
const sortSets = [
  baseRows,
  [
    { id: 'x', amount: 1, category: 'food', note: '', date: '2026-12-01', createdAt: 5 },
    { id: 'y', amount: 1, category: 'food', note: '', date: '2026-12-01', createdAt: 9 },
    { id: 'z', amount: 1, category: 'food', note: '', date: '2026-12-03', createdAt: 1 }
  ]
]
for (const rows of sortSets) add('sortExpenses', [JSON.stringify(rows)], rowsSig(st.sortExpenses(rows)))

// ---------------------------------------------------------------- summarize / widget / format
const summarizeSets = [
  [baseRows, '2026-12-01', '2026-01-01', '2026-12-02'],
  [baseRows, '2026-12-01', '2026-01-01', '2026-12-01'],
  [[{ id: 'i', amount: 500, category: 'food', note: '', date: '2026-12-02', createdAt: 1, kind: 'income' }], '2026-12-01', '2026-01-01', '2026-12-02']
]
for (const [rows, start, end, todayKey] of summarizeSets) {
  const s = st.summarize(rows, { start, end, startDay: 1 }, todayKey)
  add('summarize', [JSON.stringify(rows), start, end, todayKey],
    `${s.spent}|${s.today}|${s.count}|${s.cats.map(c => c.id + ':' + c.total).join(',')}|${rowsSig(s.rows)}`)
}
for (const n of [0, 1, 1.5, 1400.5, 120, 1234567.891, -20]) add('fmtMoney', [n], st.fmtMoney(n))
for (const key of ['2026-12-05', '2026-01-01', 'bad', '']) add('fmtDay', [key], st.fmtDay(key))

const widgetSeeds = [
  {},
  {
    rfq_expenses_v1: JSON.stringify([
      { id: 'a', amount: 100, category: 'food', note: '', date: '2026-12-01', createdAt: 1 },
      { id: 'b', amount: 20.5, category: 'transport', note: '', date: '2026-12-03', createdAt: 2 }
    ]),
    rfq_expenses_settings_v1: JSON.stringify({ startDay: 5 })
  },
  { rfq_expenses_settings_v1: JSON.stringify({ startDay: 31 }) }
]
for (const seed of widgetSeeds) {
  for (const now of ['2026-12-04T21:30:00Z', '2026-12-06T09:00:00Z']) {
    const data = st.expensesWidgetData(new MemStorage(seed), new Date(now))
    const canon = Object.keys(data).sort().map(k => `${k}=${data[k]}`).join(';')
    add('expensesWidgetData', [JSON.stringify(seed), iso(now)], canon)
  }
}

// ---------------------------------------------------------------- legacy merge
const legacySets = [
  {
    seed: {
      rfq_smart_expenses: JSON.stringify([
        { id: 'exp_1700000000000', amount: '45.5', category: 'transit', note: 'مشوار', date: '2026-11-30' },
        { id: 'exp_1700000001000', amount: 10, category: 'bills', kind: 'income', note: 'x', date: '2026-11-29', categoryLabel: 'كهربا' },
        { id: 'exp_1700000002000', amount: 'abc', category: 'food' },
        { id: 'exp_1700000003000', amount: 7, category: 'schools' }
      ])
    }
  },
  {
    seed: {
      rfq_smart_expenses: JSON.stringify([{ id: 'exp_1700000000000', amount: 45.5, category: 'food', date: '2026-11-30' }]),
      rfq_expenses_merged_v1: '1'
    }
  },
  {
    seed: {
      rfq_smart_expenses: JSON.stringify([{ id: 'exp_1700000000000', amount: 45.5, category: 'food', date: '2026-11-30' }]),
      rfq_expenses_v1: JSON.stringify([{ id: 'lg_exp_1700000000000', amount: 45.5, category: 'food', note: '', date: '2026-11-30', createdAt: 1 }])
    }
  },
  { seed: { rfq_smart_expenses: 'not json' } }
]
for (const s of legacySets) {
  const storage = new MemStorage(s.seed)
  const added = st.migrateLegacyExpenses(storage)
  const after = st.loadExpenses(storage)
  add('migrateLegacy', [JSON.stringify(s.seed), '2026-12-04T21:30:00Z'.length ? iso('2026-12-04T21:30:00Z') : 0],
    `${added}|${rowsSig(after)}`)
}

// ---------------------------------------------------------------- csv and report
const csvSets = [baseRows, [], [{ id: 'f', amount: 5, category: 'food', note: '=SUM(A1)', date: '2026-12-01', createdAt: 1 },
  { id: 'g', amount: 5.5, category: 'other', note: 'has "quote"', date: '2026-12-01', createdAt: 2 }]]
for (const rows of csvSets) add('expensesToCsv', [JSON.stringify(rows)], csv.expensesToCsv(rows))
for (const v of ['plain', '=cmd', '@user', '-5', '+1', '  =x', '"q"', '']) add('csvCell', [v], cell.csvCell(v))

const reportPeriods = [
  ['2026-12-05', '2026-01-05'], ['2026-01-05', '2026-02-05'], ['2026-03-01', '2026-04-01']
]
for (const [start, end] of reportPeriods) {
  const period = { start, end, startDay: 5 }
  const prev = rep.previousPeriod(period)
  add('previousPeriod', [start, end], `${prev.start}|${prev.end}`)
  const data = rep.expensesReportData(baseRows, period)
  add('reportData', [JSON.stringify(baseRows), start, end],
    `${data.count}|${data.total}|${data.previousTotal}|${data.previousCount}|${data.cats.map(c => c.id + ':' + c.total).join(',')}|${data.top.map(r => r.id + ':' + r.amount).join(',')}`)
}

// ---------------------------------------------------------------- write outputs
const ktStr = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const lines = ['// GENERATED by native/parity/expenses/gen-fixtures.mjs - do not edit by hand.', 'package parity.expenses', '', 'object ExpensesCases {']
const families = []
for (const c of cases) if (!families.includes(c.family)) families.push(c.family)
for (const fam of families) {
  const rows = cases.filter(c => c.family === fam)
  lines.push(`    val ${fam} = listOf(`)
  for (const r of rows) lines.push(`        listOf(${r.inputs.map(ktStr).join(', ')}),`)
  lines.push('    )')
}
lines.push('}')
fs.writeFileSync(path.join(genDir, 'ExpensesCases.kt'), lines.join('\n') + '\n')
fs.writeFileSync(path.join(outDir, 'js.json'), JSON.stringify(js) + '\n')
fs.mkdirSync(path.resolve(repo, 'app/src/test/resources/expenses'), { recursive: true })
fs.copyFileSync(path.join(outDir, 'js.json'), path.resolve(repo, 'app/src/test/resources/expenses/js.json'))
console.log(`wrote ${Object.keys(js).length} cases: ${families.map(f => `${f}=${cases.filter(c => c.family === f).length}`).join(' ')}`)
