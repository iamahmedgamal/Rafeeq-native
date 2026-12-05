package parity.export

import eg.rafeeq.app.export.FamilyWorkbooks
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import parity.resourceText
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * The medications sheet against utils/xlsx.js 2.10.53 itself: the fixture is what legacy's own
 * medicationsWorkbook produced for the same person and the same rows, unzipped part by part. Comparing the sheet
 * XML rather than the bytes keeps the test honest about what matters (the cells, the styles, the merges) while
 * letting the ZIP be written by java.util.zip instead of legacy's hand-rolled bytes.
 */
class FamilyWorkbooksTest {

    private val meds = listOf(
        FamilyWorkbooks.MedRow(
            name = "باراسيتامول", dose = "500 مجم", hrs = 8, days = 5, total = 15, taken = 3,
            ongoing = true, stopped = false, doctor = "د. سارة", diagnosis = "صداع",
            startAt = "2026-12-01T06:30:00.000Z",
            doseHistory = listOf("2026-12-01T08:30:00.000Z", "2026-12-01T16:30:00.000Z")
        ),
        FamilyWorkbooks.MedRow(
            name = "=cmd|calc", dose = "-20", hrs = 12, days = 0, total = 0, taken = 0,
            ongoing = false, stopped = true, doctor = "", diagnosis = "", startAt = null, doseHistory = emptyList()
        )
    )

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

    @Test
    fun theMedicationsSheetIsExactlyLegacys() {
        val fixture = JSONObject(resourceText("family/medications-workbook.json")).getJSONObject("parts")
        val mine = parts(FamilyWorkbooks.medications("أحمد", meds))
        for (part in listOf("xl/workbook.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml")) {
            assertEquals("part $part differs from legacy", fixture.getString(part), mine.getValue(part))
        }
    }

    @Test
    fun theSheetCarriesTheRecordOnlyLineAndNoAdvice() {
        val sheet = parts(FamilyWorkbooks.medications("أحمد", meds)).getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("بيانات أدخلها المستخدم في تطبيق رفيق زي ما هي، من غير أي نصيحة طبية."))
        assertTrue("the origin is printed as legacy printed it", sheet.contains(FamilyWorkbooks.SITE_ORIGIN))
        assertTrue("a stopped course is labelled", sheet.contains("اتوقف"))
        assertTrue("an ongoing course is labelled", sheet.contains("مستمر"))
        assertTrue("a formula-like name is neutralised", sheet.contains("'=cmd|calc"))
        assertTrue("a leading minus is neutralised", sheet.contains("'-20"))
        assertTrue("the start time is UTC to the minute", sheet.contains("2026-12-01 06:30"))
        assertTrue("a missing start time is blank", sheet.contains("<c r=\"J6\" s=\"3\"/>"))
        for (banned in listOf("يجب", "ننصح", "المعدل الطبيعي", "استشر")) {
            assertTrue("no advice word: $banned", !sheet.contains(banned))
        }
    }

    @Test
    fun theDoseLogKeepsEveryRecordedDoseInOrder() {
        val sheet = parts(FamilyWorkbooks.medications("أحمد", meds)).getValue("xl/worksheets/sheet2.xml")
        val first = sheet.indexOf("2026-12-01 08:30")
        val second = sheet.indexOf("2026-12-01 16:30")
        assertTrue("both doses are there", first > 0 && second > 0)
        assertTrue("recorded order is kept", first < second)
    }

    private val members = listOf(
        FamilyWorkbooks.FamilyMemberRow(
            id = "m1", name = "أحمد", relation = "شخصي", birthDate = "1996-12-21",
            vaccines = listOf("bcg", "hepb"), vacMeta = mapOf("bcg" to mapOf("date" to "2026-01-02", "note" to "ملاحظة"))
        ),
        FamilyWorkbooks.FamilyMemberRow(id = "m2", name = "سلمى", relation = "ابنتي", birthDate = "2024-05-01")
    )

    private fun healthWorkbook() = FamilyWorkbooks.health(
        members = members,
        medications = listOf(
            FamilyWorkbooks.MedRow(
                memberId = "m1", name = "باراسيتامول", dose = "500 مجم", hrs = 8, days = 5, total = 15, taken = 3,
                ongoing = true, doctor = "د. سارة", diagnosis = "صداع", startAt = "2026-12-01T06:30:00.000Z",
                doseHistory = listOf("2026-12-01T08:30:00.000Z")
            )
        ),
        temperature = listOf(
            FamilyWorkbooks.TemperatureRow(memberId = "m2", temp = "38.4", at = "2026-12-01T20:00:00.000Z", note = "ليل", remindAt = "2026-12-01T23:00:00.000Z")
        ),
        growth = listOf(FamilyWorkbooks.GrowthRow(memberId = "m2", date = "2026-11-01", w = 9.5, h = 75.0, head = 45.0)),
        labs = listOf(
            FamilyWorkbooks.LabRow(memberId = "m1", name = "سكر صائم", value = "92", min = "70", max = "100", date = "2026-11-20", center = "معمل النيل", photo = "x.jpg")
        )
    )

    @Test
    fun theHealthWorkbookIsExactlyLegacys() {
        val fixture = JSONObject(resourceText("family/health-workbook.json")).getJSONObject("parts")
        val mine = parts(healthWorkbook())
        assertEquals("the sheet count", 9, fixture.length())
        for (key in fixture.keys()) {
            assertEquals("part $key differs from legacy", fixture.getString(key), mine.getValue(key))
        }
    }

    @Test
    fun theHealthWorkbookKeepsTheRecordOnlyLines() {
        val sheet = parts(healthWorkbook()).getValue("xl/worksheets/sheet1.xml")
        assertTrue(sheet.contains("وليست نصيحة طبية أو نسخة احتياطية قابلة للاسترجاع."))
        assertTrue(sheet.contains("الملف يحتوي على بيانات صحية حساسة وغير مشفّرة."))
        assertTrue(sheet.contains("صور مرفقات التحاليل غير مضمّنة."))
        assertTrue(sheet.contains("لا يحتوي الملف على مواعيد جرعات مستقبلية محسوبة."))
        assertTrue(sheet.contains("لا يُعد الملف تأكيدًا طبيًا"))
        for (banned in listOf("المعدل الطبيعي", "ننصح", "يجب أن")) {
            assertTrue("no advice word anywhere: $banned", !sheet.contains(banned))
        }
    }

    @Test
    fun aWholeNumberPrintsWithoutADecimalAndAFractionKeepsIt() {
        assertEquals("70", FamilyWorkbooks.num(70.0))
        assertEquals("9.5", FamilyWorkbooks.num(9.5))
        val sheet = parts(healthWorkbook()).getValue("xl/worksheets/sheet7.xml")
        assertTrue("the height prints as legacy printed it", sheet.contains(">75<"))
        assertTrue("the weight keeps its fraction", sheet.contains(">9.5<"))
    }

    @Test
    fun aLabPhotoIsNamedAsNotIncluded() {
        val sheet = parts(healthWorkbook()).getValue("xl/worksheets/sheet8.xml")
        assertTrue(sheet.contains("نعم، غير مضمّن في الملف"))
    }

    @Test
    fun aRowWhoseMemberIsGoneSaysSoInsteadOfPrintingNothing() {
        val bytes = FamilyWorkbooks.health(
            members = members,
            labs = listOf(FamilyWorkbooks.LabRow(memberId = "m9", name = "سكر صائم", value = "92"))
        )
        val sheet = parts(bytes).getValue("xl/worksheets/sheet8.xml")
        assertTrue("an orphan row names the missing member", sheet.contains("فرد غير موجود في القائمة (m9)"))
        val blank = parts(FamilyWorkbooks.health(labs = listOf(FamilyWorkbooks.LabRow(memberId = "", name = "سكر")))).getValue("xl/worksheets/sheet8.xml")
        assertTrue("a row with no id says so", blank.contains("(بدون معرّف)"))
    }
}
