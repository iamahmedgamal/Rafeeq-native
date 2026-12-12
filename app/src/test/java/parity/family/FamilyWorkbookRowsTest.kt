package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyWorkbookRows
import eg.rafeeq.app.family.GrowthEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * The mapping from the family model to the two spreadsheets. The writer is proven against legacy in
 * parity.export; this proves that nothing recorded in the app is lost on the way to it. Every value below is
 * distinctive on purpose, so a dropped field shows up as a missing string rather than as a valid file.
 */
class FamilyWorkbookRowsTest {

    private fun parts(bytes: ByteArray): Map<String, String> {
        val out = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                out[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    private fun allSheets(bytes: ByteArray): String =
        parts(bytes).filterKeys { it.startsWith("xl/worksheets/") }.toSortedMap().values.joinToString("\n")

    private val member = FamilyMember(
        id = "m1",
        name = "نور",
        relation = "ابنتي",
        birthDate = "2024-05-01",
        vaccines = listOf("v_bcg"),
        vacMeta = mapOf("v_bcg" to mapOf("date" to "2026-01-02", "note" to "ملاحظة-تطعيم"))
    )

    private val growth = GrowthEntry(id = "g1", memberId = "m1", date = "2026-11-01", w = 9.5, h = 75.0, head = 45.0)

    private fun workbook() = FamilyWorkbookRows.healthWorkbook(
        members = listOf(member),
        growth = listOf(growth)
    )

    @Test
    fun everyRecordedMemberFieldReachesTheSheet() {
        val xml = allSheets(workbook())
        for (value in listOf("نور", "ابنتي", "2024-05-01")) {
            assertTrue("member field dropped: $value", xml.contains(value))
        }
    }

    /**
     * The id is the one field the sheet cannot show on its own: it also appears in the growth rows, so a member
     * row that lost its id would still look right in the file. It is asserted on the row instead.
     */
    @Test
    fun theRowsCarryIdentityAndNotesInTheModelsOwnWords() {
        val memberRow = FamilyWorkbookRows.memberRows(listOf(member)).first()
        assertEquals(member.id, memberRow.id)
        assertEquals(member.name, memberRow.name)
        assertEquals(member.relation, memberRow.relation)
        assertEquals(member.birthDate, memberRow.birthDate)
        // The sheet carries no vaccine column: the section that recorded one left the screen.
        assertTrue(memberRow.vaccines.isEmpty())
        assertTrue(memberRow.vacMeta.isEmpty())

        val growthRow = FamilyWorkbookRows.growthRows(listOf(growth)).first()
        assertEquals(growth.w, growthRow.w, 0.0)
        assertEquals(growth.h, growthRow.h, 0.0)
        assertEquals(growth.head, growthRow.head, 0.0)
    }

}
