#!/usr/bin/env node
// Diffs the legacy JS expectations against the Kotlin port, case by case.
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const read = f => JSON.parse(fs.readFileSync(path.join(here, 'out', f), 'utf8'))
const js = read('js.json')
const kt = read('kt.json')
const ids = [...new Set([...Object.keys(js), ...Object.keys(kt)])]
const diffs = []
for (const id of ids) if (js[id] !== kt[id]) diffs.push({ id, js: js[id], kt: kt[id] })

const byFamily = new Map()
for (const id of ids) {
  const fam = id.split('#')[0]
  const row = byFamily.get(fam) || { total: 0, bad: 0 }
  row.total++
  if (js[id] !== kt[id]) row.bad++
  byFamily.set(fam, row)
}
const lines = [...byFamily.entries()].map(([fam, r]) => `${fam}: ${r.total - r.bad}/${r.total}`)
console.log(`worship parity: ${ids.length - diffs.length}/${ids.length} cases match`)
console.log(lines.join('\n'))
if (diffs.length) {
  console.log(`\n${diffs.length} mismatch(es):`)
  for (const d of diffs.slice(0, 40)) {
    console.log(`- ${d.id}\n    js: ${String(d.js).slice(0, 300)}\n    kt: ${String(d.kt).slice(0, 300)}`)
  }
  process.exit(1)
}
