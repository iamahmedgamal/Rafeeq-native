#!/usr/bin/env node
// Writes the vaccine stage table twice from the same legacy source (native/parity/legacy/familyData.mjs,
// copied from src/data/family.js): the Kotlin literals the app ships, and the JSON fixture the parity
// test compares them against. Run from the project root: node native/parity/family/gen-vaccines.js
import fs from 'node:fs'
import { FAMILY_VACCINES } from '../legacy/familyData.mjs'

const kt = (value) => '"' + String(value).replace(/\\/g, '\\\\').replace(/"/g, '\\"').replace(/\$/g, '\\$') + '"'
const rows = (list) => 'listOf(' + (list || []).map((row) =>
  `VaccineRow(${kt(row.id)}, ${kt(row.name || '')}, ${kt(row.method || '')}, ${kt(row.place || '')}${row.supplement ? ', supplement = true' : ''})`
).join(', ') + ')'

const stages = FAMILY_VACCINES.map((stage) =>
  `        VaccineStage(${kt(stage.stage)}, ${stage.months}, ${kt(stage.label)}, mandatory = ${rows(stage.mandatory)}, optional = ${rows(stage.optional)})`
).join(',\n')

const source = `package eg.rafeeq.app.family

/**
 * The vaccination stages, generated from src/data/family.js (2.10.53) by
 * node native/parity/family/gen-vaccines.js. Do not edit by hand: regenerate, and the parity test
 * compares this list against app/src/test/resources/family/vaccines.json.
 */
object FamilyVaccines {
    val STAGES: List<VaccineStage> = listOf(
${stages}
    )

    fun stageOf(id: String): VaccineStage? = STAGES.firstOrNull { it.stage == id }
}
`

fs.writeFileSync('app/src/main/java/eg/rafeeq/app/family/FamilyVaccines.kt', source)
const fixture = FAMILY_VACCINES.map((stage) => ({
  stage: stage.stage, months: stage.months, label: stage.label,
  mandatory: (stage.mandatory || []).map((r) => ({ id: r.id, name: r.name || '', method: r.method || '', place: r.place || '', supplement: !!r.supplement })),
  optional: (stage.optional || []).map((r) => ({ id: r.id, name: r.name || '', method: r.method || '', place: r.place || '', supplement: !!r.supplement }))
}))
fs.writeFileSync('app/src/test/resources/family/vaccines.json', JSON.stringify(fixture, null, 1) + '\n')
console.log('wrote FamilyVaccines.kt and vaccines.json:', fixture.length, 'stages,',
  fixture.reduce((n, s) => n + s.mandatory.length + s.optional.length, 0), 'rows')
