package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyReport
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.VaccineRow
import eg.rafeeq.app.family.VaccineStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The report document against utils/familyReport.js (2.10.53) plus the three things the export must carry and
 * the one thing it must not: the member's own records and no other member's, the record-only line, the date it
 * was made, and no interpretation of any value.
 */
class FamilyReportTest {

    private val exported = LocalDate.parse("2026-12-05")
    private val child = FamilyMember(id = "c1", name = "يوسف", relation = "طفل", birthDate = "2025-06-01")
    private val sibling = FamilyMember(id = "c2", name = "مريم", relation = "طفلة", birthDate = "2024-05-01")

    private val stage = VaccineStage(
        "2m", 2, "شهرين",
        mandatory = listOf(VaccineRow("v1", "خماسي")),
        optional = listOf(VaccineRow("o1", "روتا"))
    )

    private val ownGrowth = GrowthEntry(id = "g1", memberId = "c1", date = "2026-11-01", w = 8.4, h = 70.5, head = 44.0)
    private val siblingGrowth = GrowthEntry(id = "g2", memberId = "c2", date = "2026-11-02", w = 99.9, h = 111.1, head = 55.5)

    private fun doc(member: FamilyMember = child, growth: List<GrowthEntry> = listOf(ownGrowth, siblingGrowth)) =
        FamilyReport.document(member, growth, exported, listOf(stage))

    @Test
    fun onlyTheMembersOwnRowsAppear() {
        val html = doc()
        assertTrue(html.contains("8.4"))
        assertTrue(html.contains("70.5"))
        assertFalse("a sibling's measurement leaked in", html.contains("99.9"))
        assertFalse(html.contains("111.1"))
        assertFalse(html.contains("مريم"))
    }

    @Test
    fun itCarriesTheRecordOnlyLineAndTheExportDate() {
        val html = doc()
        assertTrue(html.contains(FamilyReport.RECORD_ONLY))
        assertTrue(html.contains("تاريخ التصدير: 2026-12-05"))
        assertTrue(html.contains("تاريخ الميلاد: 2025-06-01"))
        assertTrue(html.contains("يوسف"))
        // The bytes handed to the export seam are the document that was tested.
        val sameInputs = FamilyReport.document(child, listOf(ownGrowth), exported)
        assertTrue(FamilyReport.bytes(child, listOf(ownGrowth), exported).contentEquals(sameInputs.toByteArray(Charsets.UTF_8)))
        assertEquals("text/html", FamilyReport.MIME)
    }

    @Test
    fun aTickedDoseCarriesItsDateAndAnUntickedOneCarriesNone() {
        val ticked = child.copy(vaccines = listOf("v1"), vacMeta = mapOf("v1" to mapOf("date" to "2026-01-02")))
        val html = doc(ticked)
        assertTrue(html.contains("<td>تم</td><td>2026-01-02</td>"))
        assertTrue(html.contains("<td>لسه</td><td></td>"))
        // The date belongs to the ticked row only: the unticked one never borrows it.
        assertEquals(1, Regex(Regex.escape("2026-01-02")).findAll(html).count())
    }

    @Test
    fun anUnsetMeasurementPrintsNothingRatherThanZero() {
        val empty = GrowthEntry(id = "g3", memberId = "c1", date = "2026-12-01")
        val html = doc(growth = listOf(empty))
        assertTrue(html.contains("<td>2026-12-01</td><td></td><td></td><td></td>"))
        assertFalse(html.contains("<td>0.0</td>"))
    }

    @Test
    fun itHoldsNoInterpretationOfAnyValue() {
        val html = doc()
        listOf("طبيعي", "المرجع", "يجب", "ننصح", "منظمة الصحة", "WHO", "المعدل").forEach { word ->
            assertFalse("the document interprets a value: $word", html.contains(word))
        }
        // No flag of any kind, which is what the lab section shows on screen but the export must not.
        listOf("أقل من", "أعلى من").forEach { word -> assertFalse(html.contains(word)) }
    }

    @Test
    fun everyValueIsEscaped() {
        val risky = child.copy(name = "<script>x</script>")
        val html = doc(member = risky)
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("&lt;script&gt;"))
    }
}
