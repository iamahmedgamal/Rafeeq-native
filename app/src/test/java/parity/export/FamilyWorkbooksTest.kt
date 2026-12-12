package parity.export

import eg.rafeeq.app.export.FamilyWorkbooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * The family workbook after the medical sections left: two sheets, the household only, in the person's own words.
 *
 * The legacy parity fixtures that used to live here (medications-workbook.json and health-workbook.json) compared
 * this writer against utils/xlsx.js part by part, and every part they compared was a medical sheet. Those sheets no
 * longer exist in the app, so the fixtures went with them; what is left is checked against what the owner asked to
 * keep - a name, a relation and a birth date, and nothing medical anywhere in the file.
 */
class FamilyWorkbooksTest {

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

    private val members = listOf(
        FamilyWorkbooks.FamilyMemberRow(id = "m1", name = "أحمد", relation = "شخصي", birthDate = "1996-12-21"),
        FamilyWorkbooks.FamilyMemberRow(id = "m2", name = "سلمى", relation = "ابنتي", birthDate = "2024-05-01")
    )

    @Test
    fun theWorkbookCarriesTheHouseholdAndNothingMedical() {
        val bytes = FamilyWorkbooks.health(members = members)
        val xml = allSheets(bytes)
        for (value in listOf("أحمد", "شخصي", "1996-12-21", "سلمى", "ابنتي", "2024-05-01")) {
            assertTrue("member field dropped: $value", xml.contains(value))
        }
        for (banned in listOf("الأدوية", "سجل الجرعات", "التطعيمات", "النمو", "الحرارة", "التحاليل", "جرعة")) {
            assertTrue("medical sheet or word still written: $banned", !xml.contains(banned))
        }
    }

    @Test
    fun theFileSaysWhatItIsAndCarriesNoAdvice() {
        val sheet = parts(FamilyWorkbooks.health(members = members)).getValue("xl/worksheets/sheet1.xml")
        assertTrue("the file names itself", sheet.contains("رفيق | أفراد الأسرة"))
        assertTrue("it says what it holds", sheet.contains("من غير أي بيانات صحية"))
        assertTrue("it says what it does not hold", sheet.contains("ولا تطعيمات"))
        assertTrue("the origin is printed", sheet.contains(FamilyWorkbooks.SITE_ORIGIN))
        for (banned in listOf("يجب", "ننصح", "المعدل الطبيعي", "استشر")) {
            assertTrue("no advice word: $banned", !sheet.contains(banned))
        }
    }

    @Test
    fun anEmptyHouseholdStillWritesAValidWorkbook() {
        val bytes = FamilyWorkbooks.health()
        assertTrue("a workbook with no members is still a workbook", bytes.isNotEmpty())
        assertEquals("two sheets, whatever the row count", 2, parts(bytes).keys.count { it.startsWith("xl/worksheets/") })
    }
}
