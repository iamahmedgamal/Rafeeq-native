// Exports the native transit bundle from the web source of truth.
// No hand editing: rerun this whenever web transit data changes.
// Usage: node tools/export-transit-data.mjs [webRoot]
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const webRoot = path.resolve(process.argv[2] || path.join(here, '..', '..', 'web-43977d08'))
const rawDir = path.join(here, '..', 'app', 'src', 'main', 'res', 'raw')
const load = async (rel) => import(pathToFileURL(path.join(webRoot, rel)).href)

const T = await load('src/data/transit.js')
const dataKeys = [
  'TRANSIT_SOURCES', 'METRO_LINES', 'METRO_STATIONS', 'LRT_AND_MONORAIL',
  'TRAIN_STATIONS', 'TRAIN_CLASSES', 'TRAINS', 'BRT_ROUTE', 'MICROBUS_HUBS',
  'GIZA_YARDS', 'PUBLIC_BUSES', 'METRO_SUBSCRIPTIONS', 'INTERCITY_BUSES',
  'CTA_EPAYMENT_FARES', 'GIZA_INTERNAL_SERVICE_SHEET', 'CTA_STUDENT_NOTE',
]
const data = Object.fromEntries(dataKeys.map((k) => {
  if (!(k in T)) throw new Error(`web transit.js no longer exports ${k}`)
  return [k, T[k]]
}))

const enr = await load('src/data/enrSampleFares.js')
const conflicts = await load('src/data/enrTimeConflicts.js')
const sj = await load('src/data/superjetSample.js')
const sj24 = await load('src/data/superjetSample24.js')
const notes = await load('src/data/superjetAppNotes.js')
const nile = await load('src/data/nileBus.js')
const tips = await load('src/data/transferTips.js')
const dated = await load('src/data/enrDatedReads.js')
const extra = {
  ENR_SAMPLE: enr.ENR_SAMPLE,
  ENR_CROSS_CHECKS: enr.ENR_CROSS_CHECKS,
  ENR_SAMPLE_FARES: enr.ENR_SAMPLE_FARES,
  ENR_TIME_CONFLICTS_1124: conflicts.ENR_TIME_CONFLICTS_1124,
  ENR_CONFLICT_DATES: conflicts.ENR_CONFLICT_DATES,
  SUPERJET_SAMPLE: sj.SUPERJET_SAMPLE,
  SUPERJET_SAMPLE_24: sj24.SUPERJET_SAMPLE_24,
  SUPERJET_APP_NOTES: notes.SUPERJET_APP_NOTES,
  NILE_BUS: nile.NILE_BUS,
  TRANSFER_TIPS: tips.TRANSFER_TIPS,
  ENR_DATED_READS: dated.ENR_DATED_READS,
}
for (const [k, v] of Object.entries(extra)) {
  if (v === undefined) throw new Error(`web source no longer exports ${k}`)
}

fs.writeFileSync(path.join(rawDir, 'transit_data.json'), JSON.stringify(data))
fs.writeFileSync(path.join(rawDir, 'transit_extra.json'), JSON.stringify(extra))
const counts = (o) => Object.entries(o)
  .map(([k, v]) => `${k}:${Array.isArray(v) ? v.length : typeof v}`).join(' ')
console.log('transit_data ', counts(data))
console.log('transit_extra', counts(extra))
