package eg.rafeeq.app.family

import eg.rafeeq.app.export.FamilyWorkbooks

/**
 * The family model as the two spreadsheets need it (utils/xlsx.js 2.10.53).
 *
 * This lives outside the screen so the mapping can be tested. A field that is recorded in the app and dropped on
 * the way to the sheet is exactly the kind of bug a render cannot show and a test of the writer alone cannot
 * catch: the workbook would still be valid, still match legacy for the fields it was given, and silently lose
 * somebody's lab note. Every field here is carried in the model's own words, and nothing is computed.
 */
object FamilyWorkbookRows {

    fun medicationRows(meds: List<FamilyMed>): List<FamilyWorkbooks.MedRow> = meds.map {
        FamilyWorkbooks.MedRow(
            memberId = it.memberId,
            name = it.name,
            dose = it.dose,
            hrs = it.hrs,
            days = it.days,
            total = it.total,
            taken = it.taken,
            ongoing = it.ongoing,
            stopped = it.stopped,
            doctor = it.doctor,
            diagnosis = it.diag,
            startAt = it.startAt,
            doseHistory = it.doseHistory
        )
    }

    fun memberRows(members: List<FamilyMember>): List<FamilyWorkbooks.FamilyMemberRow> = members.map {
        FamilyWorkbooks.FamilyMemberRow(
            id = it.id,
            name = it.name,
            relation = it.relation,
            birthDate = it.birthDate,
            vaccines = it.vaccines,
            vacMeta = it.vacMeta
        )
    }

    fun temperatureRows(fevers: List<FeverEntry>): List<FamilyWorkbooks.TemperatureRow> = fevers.map {
        FamilyWorkbooks.TemperatureRow(
            memberId = it.memberId, temp = it.temp, at = it.at, note = it.note, remindAt = it.remindAt
        )
    }

    fun growthRows(entries: List<GrowthEntry>): List<FamilyWorkbooks.GrowthRow> = entries.map {
        FamilyWorkbooks.GrowthRow(memberId = it.memberId, date = it.date, w = it.w, h = it.h, head = it.head)
    }

    fun labRows(entries: List<LabEntry>): List<FamilyWorkbooks.LabRow> = entries.map {
        FamilyWorkbooks.LabRow(
            memberId = it.memberId, name = it.name, value = it.value, min = it.min, max = it.max,
            date = it.date, center = it.center, note = it.note, photo = it.photo
        )
    }

    /** The vaccine id to name map the health sheet prints in place of a bare id. */
    fun vaccineLabels(): Map<String, String> =
        FamilyVaccines.STAGES.flatMap { it.mandatory + it.optional }.associate { it.id to it.name }

    /** One member's medications, as the medications workbook. */
    fun medicationsWorkbook(memberName: String, meds: List<FamilyMed>): ByteArray =
        FamilyWorkbooks.medications(memberName, medicationRows(meds))

    /** The whole family, as the health workbook. */
    fun healthWorkbook(
        members: List<FamilyMember>,
        meds: List<FamilyMed>,
        fevers: List<FeverEntry>,
        growth: List<GrowthEntry>,
        labs: List<LabEntry>
    ): ByteArray = FamilyWorkbooks.health(
        members = memberRows(members),
        medications = medicationRows(meds),
        temperature = temperatureRows(fevers),
        growth = growthRows(growth),
        labs = labRows(labs),
        vaccineLabels = vaccineLabels()
    )
}
