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

    fun memberRows(members: List<FamilyMember>): List<FamilyWorkbooks.FamilyMemberRow> = members.map {
        FamilyWorkbooks.FamilyMemberRow(
            id = it.id,
            name = it.name,
            relation = it.relation,
            birthDate = it.birthDate,
            // The vaccination section left the screen, so the sheet prints no vaccine column: the ids a
            // stored profile still carries would otherwise appear as bare codes with no name to read.
            vaccines = emptyList(),
            vacMeta = emptyMap()
        )
    }

    fun growthRows(entries: List<GrowthEntry>): List<FamilyWorkbooks.GrowthRow> = entries.map {
        FamilyWorkbooks.GrowthRow(memberId = it.memberId, date = it.date, w = it.w, h = it.h, head = it.head)
    }

    /** The whole family, as the health workbook: the household and its growth records. */
    fun healthWorkbook(
        members: List<FamilyMember>,
        growth: List<GrowthEntry>
    ): ByteArray = FamilyWorkbooks.health(
        members = memberRows(members),
        growth = growthRows(growth)
    )
}
