package parity.family

import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyVaccines
import eg.rafeeq.app.family.FamilyWorkbookRows
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.LabEntry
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

    private val med = FamilyMed(
        id = "d1",
        memberId = "m1",
        name = "دواء-اسم",
        dose = "5 مل",
        hrs = 8,
        days = 7,
        total = 21,
        taken = 4,
        startAt = "2026-12-01T06:30:00.000Z",
        ongoing = true,
        stopped = true,
        doctor = "د. منى",
        diag = "تشخيص-خاص",
        doseHistory = listOf("2026-12-01T08:00:00.000Z")
    )

    private val fever = FeverEntry(
        id = "f1", memberId = "m1", temp = "38.1", at = "2026-12-01T20:00:00.000Z",
        note = "ملاحظة-حرارة", remindAt = "2026-12-01T23:00:00.000Z"
    )

    private val growth = GrowthEntry(id = "g1", memberId = "m1", date = "2026-11-01", w = 9.5, h = 75.0, head = 45.0)

    private val lab = LabEntry(
        id = "l1", memberId = "m1", name = "تحليل-اسم", value = "92", min = "70", max = "100",
        date = "2026-11-20", center = "معمل-اسم", note = "ملاحظة-تحليل", photo = "صورة.jpg"
    )

    private fun workbook() = FamilyWorkbookRows.healthWorkbook(
        members = listOf(member),
        meds = listOf(med),
        fevers = listOf(fever),
        growth = listOf(growth),
        labs = listOf(lab)
    )

    @Test
    fun everyRecordedMemberFieldReachesTheSheet() {
        val xml = allSheets(workbook())
        for (value in listOf("نور", "ابنتي", "2024-05-01")) {
            assertTrue("member field dropped: $value", xml.contains(value))
        }
    }

    @Test
    fun everyRecordedMedicationFieldReachesTheSheet() {
        val xml = allSheets(workbook())
        for (value in listOf("دواء-اسم", "5 مل", "8", "7", "21", "4", "د. منى", "تشخيص-خاص", "2026-12-01 06:30", "مستمر", "اتوقف")) {
            assertTrue("medication field dropped: $value", xml.contains(value))
        }
        assertTrue("the dose history is carried", xml.contains("2026-12-01 08:00"))
    }

    @Test
    fun everyRecordedFeverGrowthAndLabFieldReachesTheSheet() {
        val xml = allSheets(workbook())
        for (value in listOf(
            "38.1", "ملاحظة-حرارة", "2026-12-01 23:00",
            "2026-11-01", "9.5", "75", "45",
            "تحليل-اسم", "92", "70", "100", "معمل-اسم", "ملاحظة-تحليل"
        )) {
            assertTrue("row field dropped: $value", xml.contains(value))
        }
        assertTrue("the lab photo is named as not included", xml.contains("نعم، غير مضمّن في الملف"))
    }

    @Test
    fun aVaccinePrintsItsNameNotItsId() {
        val xml = allSheets(workbook())
        val name = FamilyVaccines.STAGES.flatMap { it.mandatory + it.optional }.first { it.id == "v_bcg" }.name
        assertTrue("the vaccine name is printed", xml.contains(name))
        assertTrue("the recorded date and note are printed", xml.contains("2026-01-02") && xml.contains("ملاحظة-تطعيم"))
    }

    @Test
    fun oneMembersWorkbookCarriesThatMemberOnly() {
        val other = FamilyMed(id = "d2", memberId = "m2", name = "دواء-تاني", dose = "1", hrs = 12)
        val all = listOf(med, other)
        assertEquals(
            "the row keeps the member it belongs to",
            listOf("m1", "m2"),
            FamilyWorkbookRows.medicationRows(all).map { it.memberId }
        )
        val xml = parts(FamilyWorkbookRows.medicationsWorkbook("نور", all.filter { it.memberId == "m1" }))
            .getValue("xl/worksheets/sheet1.xml")
        assertTrue(xml.contains("نور"))
        assertTrue(xml.contains("دواء-اسم"))
        assertTrue("another member's medication is not in this file", !xml.contains("دواء-تاني"))
    }

    /**
     * The id is the one field the sheet cannot show on its own: "m1" also appears in the medication row, so a
     * member row that lost its id would still look right in the file. It is asserted on the row instead.
     */
    @Test
    fun theRowsCarryIdentityAndNotesInTheModelsOwnWords() {
        val memberRow = FamilyWorkbookRows.memberRows(listOf(member)).first()
        assertEquals(member.id, memberRow.id)
        assertEquals(member.name, memberRow.name)
        assertEquals(member.relation, memberRow.relation)
        assertEquals(member.birthDate, memberRow.birthDate)
        assertEquals(member.vaccines, memberRow.vaccines)
        assertEquals(member.vacMeta, memberRow.vacMeta)

        val feverRow = FamilyWorkbookRows.temperatureRows(listOf(fever)).first()
        assertEquals("m1", feverRow.memberId)
        assertEquals(fever.temp, feverRow.temp)
        assertEquals(fever.at, feverRow.at)
        assertEquals(fever.note, feverRow.note)
        assertEquals(fever.remindAt, feverRow.remindAt)

        val growthRow = FamilyWorkbookRows.growthRows(listOf(growth)).first()
        assertEquals(growth.w, growthRow.w, 0.0)
        assertEquals(growth.h, growthRow.h, 0.0)
        assertEquals(growth.head, growthRow.head, 0.0)

        val labRow = FamilyWorkbookRows.labRows(listOf(lab)).first()
        assertEquals("m1", labRow.memberId)
        assertEquals(lab.center, labRow.center)
        assertEquals("the lab note is carried", lab.note, labRow.note)
        assertEquals("the lab photo name is carried", lab.photo, labRow.photo)
    }

    @Test
    fun theRowsCarryEveryFieldInTheModelsOwnWords() {
        val rows = FamilyWorkbookRows.medicationRows(listOf(med))
        assertEquals(1, rows.size)
        val row = rows.first()
        assertEquals("m1", row.memberId)
        assertEquals(med.name, row.name)
        assertEquals(med.dose, row.dose)
        assertEquals(med.hrs, row.hrs)
        assertEquals(med.days, row.days)
        assertEquals(med.total, row.total)
        assertEquals(med.taken, row.taken)
        assertEquals(med.ongoing, row.ongoing)
        assertEquals(med.stopped, row.stopped)
        assertEquals(med.doctor, row.doctor)
        assertEquals("the diagnosis keeps its model spelling", med.diag, row.diagnosis)
        assertEquals(med.startAt, row.startAt)
        assertEquals(med.doseHistory, row.doseHistory)
    }
}
