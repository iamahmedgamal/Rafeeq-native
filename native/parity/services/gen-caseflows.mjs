#!/usr/bin/env node
// Generates app/src/main/java/eg/rafeeq/app/services/ServiceCaseFlows.kt from the legacy
// React data (native/parity/legacy/src/data/variants.js), which is the copy of the web
// repo's src/data/variants.js. Run from the repo root:
//   node native/parity/services/gen-caseflows.mjs [--legacy PATH] [--out PATH]
//
// What is ported verbatim: every variant's id, name, docs, steps, note, goto, office,
// online, channel, fees (label/price/state), feeNote, feeUnpublished, checkedAt, readAt and
// its sources. Arabic text is copied byte for byte; nothing is translated or reworded.
//
// What is NOT rendered: citations and source links. Ahmed's rule (item 13, 2026-12-09) puts
// every source in one place, «حسابي» > «مصادر المعلومات», not beside each paper or case. The
// links are still carried in the data (VariantSource) so the sources page can read them
// without a second scrape of the web file.
//
// Cases: SERVICES in SERVICE_CASE_FLOWS keep their hand-made cases (the id-card under-15
// split). Every other service with variants gets one case per variant, in the file's order,
// labelled with the variant's own name: the same list the web shows in its case picker.

import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '../../..')
const argOf = (flag, fallback) => {
  const i = process.argv.indexOf(flag)
  return i > -1 && process.argv[i + 1] ? path.resolve(process.argv[i + 1]) : fallback
}
const legacy = argOf('--legacy', path.join(repo, 'native/parity/legacy/src/data/variants.js'))
const out = argOf('--out', path.join(repo, 'app/src/main/java/eg/rafeeq/app/services/ServiceCaseFlows.kt'))

const { VARIANTS, VARIANTS_NOTE, SERVICE_CASE_FLOWS } = await import(pathToFileURL(legacy).href)

// Kotlin string literal. JSON escaping covers " \ and control chars; `$` starts a template
// expression in Kotlin, so it is escaped separately.
const k = s => JSON.stringify(String(s)).replace(/\$/g, '\\$')
const list = (rows, f) => 'listOf(' + rows.map(f).join(', ') + ')'
const opt = (v, f) => (v === undefined || v === null || v === '' ? null : f(v))

// The same rule ServiceCatalog applies to the bundled service rows: an "unconfirmed" fee is
// never printed as a price, and «غير مؤكد» is a state, not a figure.
const feePrice = fee => {
  const price = String(fee.price || '')
  if (!price || price === 'غير مؤكد' || fee.state === 'unconfirmed') return null
  return price
}
const docText = d => (typeof d === 'string' ? d : d && typeof d.text === 'string' ? d.text : null)

const variantLine = v => {
  const args = [`id = ${k(v.id)}`, `name = ${k(v.name)}`]
  const docs = (v.docs || []).map(docText).filter(Boolean)
  if (docs.length) args.push(`docs = ${list(docs, k)}`)
  if ((v.steps || []).length) args.push(`steps = ${list(v.steps, k)}`)
  if (v.note) args.push(`note = ${k(v.note)}`)
  if (v.goto) args.push(`goto = ${k(v.goto)}`)
  if (v.office) args.push(`office = ${k(v.office)}`)
  if (v.online) args.push(`online = ${k(v.online)}`)
  if (v.channel) args.push(`channel = ${k(v.channel)}`)
  if ((v.fees || []).length) {
    // A null price is "no figure published"; an empty string would print a blank figure.
    args.push('fees = ' + list(v.fees, f =>
      `ServiceFee(label = ${k(f.label)}, price = ${feePrice(f) === null ? 'null' : k(feePrice(f))}, state = ${k(f.state || 'missing')})`
    ))
  }
  if (v.feeNote) args.push(`feeNote = ${k(v.feeNote)}`)
  if (v.feeUnpublished === true) args.push('feeUnpublished = true')
  if ((v.sources || []).length) args.push('sources = ' + list(v.sources, s => `VariantSource(label = ${k(s.label || '')}, url = ${k(s.url || '')})`))
  if (v.source) args.push(`source = ${k(v.source)}`)
  if (v.checkedAt) args.push(`checkedAt = ${k(v.checkedAt)}`)
  if (v.readAt) args.push(`readAt = ${k(v.readAt)}`)
  return `            ServiceVariant(${args.join(', ')}),`
}

const caseLine = (service, c) => {
  const args = [`id = ${k(c.id)}`]
  const v = (VARIANTS[service] || []).find(x => x.id === c.variantId)
  const label = c.label || (v ? v.name : c.id)
  args.push(`label = ${k(label)}`)
  if (c.variantId) args.push(`variantId = ${k(c.variantId)}`)
  if (c.hideType === true) args.push('hideType = true')
  if (c.hideDocs === true) args.push('hideDocs = true')
  if (c.notice) args.push(`notice = ${k(c.notice)}`)
  return `                ServiceCase(${args.join(', ')}),`
}

const serviceIds = Object.keys(VARIANTS)
const blocks = []
for (const service of serviceIds) {
  const rows = VARIANTS[service]
  blocks.push(`        ${k(service)} to listOf(`)
  for (const v of rows) blocks.push(variantLine(v))
  blocks.push('        ),')
}

const flowBlocks = []
for (const service of serviceIds) {
  const hand = SERVICE_CASE_FLOWS[service]
  const cases = hand
    ? hand.cases
    : VARIANTS[service].map(v => ({ id: v.id, variantId: v.id, label: v.name }))
  flowBlocks.push(`        ${k(service)} to ServiceCaseFlow(`)
  flowBlocks.push(`            serviceId = ${k(service)},`)
  flowBlocks.push('            cases = listOf(')
  for (const c of cases) flowBlocks.push(caseLine(service, c))
  flowBlocks.push('            ),')
  flowBlocks.push('        ),')
}

const header = `package eg.rafeeq.app.services

/**
 * Case-first staged flow for government services (item 19, 2026-12-09).
 *
 * GENERATED, do not hand-edit. Regenerate with:
 *   node native/parity/services/gen-caseflows.mjs
 * The input is native/parity/legacy/src/data/variants.js, the copy of the web repo's
 * src/data/variants.js, so every case here is the case the website publishes, with the same
 * Arabic wording: papers, steps, fees, notes, place of submission and online line.
 *
 * The case comes first, then the type (the fee options), then the checklist. A case flagged
 * hideDocs/hideType shows its notice instead of a list it does not have. A variant with a
 * \`goto\` navigates to the target service instead of a checklist.
 *
 * Fees: a case whose own fee rows are published replaces the service's rows for that case
 * (web feesOf); a case marked feeUnpublished shows who sets the fee instead of borrowing the
 * service tariff (the under-15 passport must not print the adult 705).
 *
 * Sources rule (item 13, 2026-12-09): citations and source links are NOT rendered. Sources
 * live only in «حسابي» > «مصادر المعلومات». They are carried in the data below so that page
 * can read them without re-scraping the web file.
 *
 * Variant rows with empty docs/steps inherit the service record's own lists (the first-issue
 * national ID case inherits the record list).
 */

const val VARIANTS_NOTE = ${k(VARIANTS_NOTE)}

/** A source a case cites. Data only: the «مصادر المعلومات» page owns what is displayed. */
data class VariantSource(val label: String, val url: String)

data class ServiceVariant(
    val id: String,
    val name: String,
    val docs: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val note: String? = null,
    val goto: String? = null,
    val office: String? = null,
    val online: String? = null,
    /** "office" / "online" as the web states it; the online line is [online]. */
    val channel: String? = null,
    /** The case's own fee rows; empty means the service's rows stand. */
    val fees: List<ServiceFee> = emptyList(),
    /** Who sets the fee when the case publishes none (with [feeUnpublished]). */
    val feeNote: String? = null,
    val feeUnpublished: Boolean = false,
    val sources: List<VariantSource> = emptyList(),
    /** A single source URL the web row carries instead of a list. */
    val source: String? = null,
    val checkedAt: String? = null,
    val readAt: String? = null,
    val duration: String? = null,
    val publishedFees: Boolean = false,
    val publishedName: Boolean = false,
    val contentSources: List<eg.rafeeq.app.datapacks.ContentSource> = emptyList(),
)

data class ServiceCase(
    val id: String,
    val label: String,
    val variantId: String? = null,
    val hideType: Boolean = false,
    val hideDocs: Boolean = false,
    val notice: String? = null,
)

data class ServiceCaseFlow(val serviceId: String, val cases: List<ServiceCase>)

object ServiceCaseFlows {
    val VARIANTS: Map<String, List<ServiceVariant>> = mapOf(
${blocks.join('\n')}
    )

    val FLOWS: Map<String, ServiceCaseFlow> = mapOf(
${flowBlocks.join('\n')}
    )

    fun flowFor(serviceId: String): ServiceCaseFlow? = FLOWS[serviceId]
    fun variantFor(serviceId: String, variantId: String, content: eg.rafeeq.app.datapacks.AppContent = eg.rafeeq.app.datapacks.AppContent.EMPTY): ServiceVariant? =
        eg.rafeeq.app.datapacks.AppContentReaders.variant(VARIANTS[serviceId]?.firstOrNull { it.id == variantId }, serviceId, content)
}
`

if (process.argv.includes('--check')) {
  const current = fs.existsSync(out) ? fs.readFileSync(out, 'utf8') : ''
  if (current !== header) {
    console.error(`check: ${path.relative(repo, out)} is stale - run node native/parity/services/gen-caseflows.mjs`)
    process.exit(1)
  }
  console.log(`check: ${path.relative(repo, out)} matches its input`)
  process.exit(0)
}
fs.writeFileSync(out, header)
const variants = serviceIds.reduce((n, s) => n + VARIANTS[s].length, 0)
console.log(`wrote ${out}`)
console.log(`services ${serviceIds.length}, variants ${variants}, cases ${serviceIds.reduce((n, s) => n + (SERVICE_CASE_FLOWS[s] ? SERVICE_CASE_FLOWS[s].cases.length : VARIANTS[s].length), 0)}`)
