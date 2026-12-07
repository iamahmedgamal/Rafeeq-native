#!/usr/bin/env node
// Diffs a parity run: <dir>/out/js.json (legacy) against <dir>/out/kt.json (Kotlin port).
// Usage: node native/parity/compare.mjs native/parity/worship
import fs from 'node:fs'
import path from 'node:path'

const dir = process.argv[2] || '.'
const label = path.basename(dir)
const read = f => JSON.parse(fs.readFileSync(path.join(dir, 'out', f), 'utf8'))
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
console.log(`${label} parity: ${ids.length - diffs.length}/${ids.length} cases match`)
console.log([...byFamily.entries()].map(([fam, r]) => `${fam}: ${r.total - r.bad}/${r.total}`).join('\n'))
if (diffs.length) {
  console.log(`\n${diffs.length} mismatch(es):`)
  for (const d of diffs.slice(0, 40)) {
    console.log(`- ${d.id}\n    js: ${String(d.js).slice(0, 300)}\n    kt: ${String(d.kt).slice(0, 300)}`)
  }
  process.exit(1)
}
