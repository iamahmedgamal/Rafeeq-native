package parity.export

import eg.rafeeq.app.export.Xlsx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

/**
 * utils/xlsx.js 2.10.53. The writer is judged by what the file contains, not by its bytes: the ZIP is read back
 * with java.util.zip, every part is checked for the legacy order and names, and the cell rules (formula
 * injection, control characters, XML escaping, empty cells) are checked on the XML that a spreadsheet would read.
 */
class XlsxTest {

    private fun parts(bytes: ByteArray): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                out += entry.name to zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return out
    }

    private fun sheet(rows: List<List<String>>, widths: List<Int> = emptyList(), styles: Map<Int, Int> = emptyMap(), merges: List<String> = emptyList()) =
        Xlsx.Sheet("ورقة", rows, widths, styles, emptyMap(), merges)

    @Test
    fun thePackageHasTheLegacyPartsInLegacysOrder() {
        val bytes = Xlsx.build(listOf(sheet(listOf(listOf("a"))), Xlsx.Sheet("ثانية", listOf(listOf("b")))))
        val names = parts(bytes).map { it.first }
        assertEquals(
            listOf(
                "[Content_Types].xml", "xl/styles.xml", "_rels/.rels", "xl/workbook.xml", "xl/_rels/workbook.xml.rels",
                "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml"
            ),
            names
        )
        val byName = parts(bytes).toMap()
        assertTrue("both sheets are declared", byName.getValue("[Content_Types].xml").contains("/xl/worksheets/sheet2.xml"))
        assertTrue("the workbook names both sheets", byName.getValue("xl/workbook.xml").contains("name=\"ثانية\""))
        assertTrue("a styles relationship exists", byName.getValue("xl/_rels/workbook.xml.rels").contains("Target=\"styles.xml\""))
    }

    @Test
    fun aSheetReadsRightToLeftAndPrintsAcross() {
        val xml = parts(Xlsx.build(listOf(sheet(listOf(listOf("س"), listOf("ص")), widths = listOf(26, 12), merges = listOf("A1:B1"))))).toMap().getValue("xl/worksheets/sheet1.xml")
        assertTrue(xml.contains("rightToLeft=\"1\""))
        assertTrue(xml.contains("orientation=\"landscape\""))
        assertTrue(xml.contains("fitToWidth=\"1\" fitToHeight=\"0\""))
        assertTrue(xml.contains("<col min=\"2\" max=\"2\" width=\"12\" customWidth=\"1\"/>"))
        assertTrue(xml.contains("<mergeCell ref=\"A1:B1\"/>"))
        assertTrue("cells are inline strings", xml.contains("t=\"inlineStr\""))
    }

    @Test
    fun aCellThatStartsLikeAFormulaIsNeutralised() {
        assertEquals("'=SUM(A1:A2)", Xlsx.sanitizeCell("=SUM(A1:A2)"))
        assertEquals("'+20", Xlsx.sanitizeCell("+20"))
        assertEquals("'-20", Xlsx.sanitizeCell("-20"))
        assertEquals("'@here", Xlsx.sanitizeCell("@here"))
        assertEquals("'\t20", Xlsx.sanitizeCell("\t20"))
        assertEquals("'\r20", Xlsx.sanitizeCell("\r20"))
        assertEquals("20 mg", Xlsx.sanitizeCell("20 mg"))
        assertEquals("a = b", Xlsx.sanitizeCell("a = b"))
        assertEquals("", Xlsx.sanitizeCell(null))
    }

    @Test
    fun controlCharactersNeverReachTheXml() {
        assertEquals("أ ب", Xlsx.clean("أ\u0001 ب\u001F"))
        assertEquals("keep\ttabs and\nnewlines", Xlsx.clean("keep\ttabs and\nnewlines"))
        val xml = parts(Xlsx.build(listOf(sheet(listOf(listOf("a\u0007b")))))).toMap().getValue("xl/worksheets/sheet1.xml")
        assertTrue("the bell is gone", !xml.contains("\u0007"))
        assertTrue(xml.contains("ab"))
    }

    @Test
    fun markupInAValueIsEscaped() {
        val xml = parts(Xlsx.build(listOf(sheet(listOf(listOf("a & b <c> \"d\"")))))).toMap().getValue("xl/worksheets/sheet1.xml")
        assertTrue(xml.contains("a &amp; b &lt;c&gt; &quot;d&quot;"))
    }

    @Test
    fun anEmptyBodyCellKeepsItsStyleAndAnEmptyHeaderCellIsDropped() {
        val xml = parts(Xlsx.build(listOf(sheet(listOf(listOf("", "x"), listOf("")), styles = mapOf(0 to 1, 1 to 3))))).toMap().getValue("xl/worksheets/sheet1.xml")
        assertTrue("a body cell is written so its border stays", xml.contains("<c r=\"A2\" s=\"3\"/>"))
        assertTrue("an empty header cell is not written", !xml.contains("r=\"A1\""))
    }

    @Test
    fun aSheetNameIsCleanedAndCapped() {
        val names = parts(Xlsx.build(listOf(
            Xlsx.Sheet("سجل/الأدوية", listOf(listOf("a"))),
            Xlsx.Sheet("", listOf(listOf("b"))),
            Xlsx.Sheet("x".repeat(40), listOf(listOf("c")))
        ))).toMap().getValue("xl/workbook.xml")
        assertTrue("a slash cannot be in a sheet name", names.contains("name=\"سجل الأدوية\""))
        assertTrue("a nameless sheet falls back", names.contains("name=\"Sheet2\""))
        assertTrue("a long name is cut to 31", names.contains("name=\"${"x".repeat(31)}\""))
        assertTrue(!names.contains("x".repeat(32)))
    }

    @Test
    fun theColumnLettersFollowTheSpreadsheetRule() {
        assertEquals("A", Xlsx.colName(0))
        assertEquals("Z", Xlsx.colName(25))
        assertEquals("AA", Xlsx.colName(26))
        assertEquals("AB", Xlsx.colName(27))
        assertEquals("ZZ", Xlsx.colName(701))
        assertEquals("AAA", Xlsx.colName(702))
    }
}
