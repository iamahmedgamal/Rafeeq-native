package eg.rafeeq.app.export

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * utils/xlsx.js 2.10.53: a minimal .xlsx writer with no dependency, OOXML in a stored ZIP, text only.
 *
 * Every cell is an inline string, the sheet reads right to left, and the page is set up landscape with
 * fit-to-width so a phone-width table prints on one page across. Legacy wrote the ZIP by hand; this uses
 * java.util.zip with the stored method, so the parts and their order are the same and no compression
 * library is added.
 */
object Xlsx {

    /** One sheet. Styles: 0 plain, 1 header, 2 title, 3 body, 4 note. */
    data class Sheet(
        val name: String,
        val rows: List<List<String>>,
        val widths: List<Int> = emptyList(),
        val styles: Map<Int, Int> = emptyMap(),
        val heights: Map<Int, Int> = emptyMap(),
        val merges: List<String> = emptyList()
    )

    /** XML 1.0 cannot carry most control characters, so they are dropped before anything else. */
    fun clean(value: String?): String =
        (value ?: "").replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\uFFFE\\uFFFF]"), "")

    /**
     * Spreadsheet formula injection: a cell that starts with = + - @ tab or CR gets an apostrophe in front,
     * so a member's note can never be read as a formula when the file opens in Excel.
     */
    fun sanitizeCell(value: String?): String {
        val text = clean(value)
        return if (text.isNotEmpty() && (text[0] == '=' || text[0] == '+' || text[0] == '-' || text[0] == '@' || text[0] == '\t' || text[0] == '\r')) "'$text" else text
    }

    fun colName(index: Int): String {
        var n = index + 1
        var s = ""
        while (n > 0) {
            val r = (n - 1) % 26
            s = ('A' + r) + s
            n = (n - 1) / 26
        }
        return s
    }

    private fun esc(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun sheetXml(sheet: Sheet): String {
        val cols = if (sheet.widths.isEmpty()) "" else "<cols>" + sheet.widths.mapIndexed { i, w ->
            "<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>"
        }.joinToString("") + "</cols>"
        val body = sheet.rows.mapIndexed { r, row ->
            val style = sheet.styles[r] ?: 3
            val height = sheet.heights[r]?.let { " ht=\"$it\" customHeight=\"1\"" } ?: ""
            val cells = row.mapIndexed { c, value ->
                val text = sanitizeCell(value)
                when {
                    text.isEmpty() && style == 3 -> "<c r=\"${colName(c)}${r + 1}\" s=\"3\"/>"
                    text.isEmpty() -> ""
                    else -> "<c r=\"${colName(c)}${r + 1}\" s=\"$style\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(text)}</t></is></c>"
                }
            }.joinToString("")
            "<row r=\"${r + 1}\"$height>$cells</row>"
        }.joinToString("")
        val merge = if (sheet.merges.isEmpty()) "" else
            "<mergeCells count=\"${sheet.merges.size}\">" + sheet.merges.joinToString("") { "<mergeCell ref=\"$it\"/>" } + "</mergeCells>"
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr><sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\"/></sheetViews>$cols<sheetData>$body</sheetData>$merge<pageMargins left=\"0.5\" right=\"0.5\" top=\"0.6\" bottom=\"0.6\" header=\"0.3\" footer=\"0.3\"/><pageSetup paperSize=\"9\" orientation=\"landscape\" fitToWidth=\"1\" fitToHeight=\"0\"/></worksheet>"
    }

    private const val STYLES = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><fonts count=\"3\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"14\"/><color rgb=\"FF0F5C54\"/><name val=\"Calibri\"/></font></fonts><fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill><fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFE3F1EE\"/><bgColor indexed=\"64\"/></patternFill></fill></fills><borders count=\"2\"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style=\"thin\"><color rgb=\"FFBBBBBB\"/></left><right style=\"thin\"><color rgb=\"FFBBBBBB\"/></right><top style=\"thin\"><color rgb=\"FFBBBBBB\"/></top><bottom style=\"thin\"><color rgb=\"FFBBBBBB\"/></bottom><diagonal/></border></borders><cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs><cellXfs count=\"5\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/><xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"1\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyBorder=\"1\" applyAlignment=\"1\"><alignment horizontal=\"center\" vertical=\"center\" wrapText=\"1\"/></xf><xf numFmtId=\"0\" fontId=\"2\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyAlignment=\"1\"><alignment vertical=\"center\"/></xf><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"1\" xfId=\"0\" applyBorder=\"1\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyAlignment=\"1\"><alignment vertical=\"top\" wrapText=\"1\"/></xf></cellXfs></styleSheet>"

    /** The part names and their order, as legacy wrote them. */
    fun build(sheets: List<Sheet>): ByteArray {
        val list = sheets.mapIndexed { i, sheet ->
            sheet.copy(
                name = clean(sheet.name).replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(31).ifBlank { "Sheet${i + 1}" }
            )
        }
        val parts = mutableListOf<Pair<String, String>>()
        parts += "[Content_Types].xml" to (
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>" +
            list.indices.joinToString("") { "<Override PartName=\"/xl/worksheets/sheet${it + 1}.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>" } +
            "</Types>"
            )
        parts += "xl/styles.xml" to STYLES
        parts += "_rels/.rels" to "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>"
        parts += "xl/workbook.xml" to (
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>" +
            list.mapIndexed { i, sheet -> "<sheet name=\"${esc(sheet.name)}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>" }.joinToString("") +
            "</sheets></workbook>"
            )
        parts += "xl/_rels/workbook.xml.rels" to (
            "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" +
            list.indices.joinToString("") { "<Relationship Id=\"rId${it + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet${it + 1}.xml\"/>" } +
            "<Relationship Id=\"rId${list.size + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/></Relationships>"
            )
        list.forEachIndexed { i, sheet -> parts += "xl/worksheets/sheet${i + 1}.xml" to sheetXml(sheet) }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, text) in parts) {
                val bytes = text.toByteArray(Charsets.UTF_8)
                val entry = ZipEntry(name)
                entry.method = ZipEntry.STORED
                entry.size = bytes.size.toLong()
                entry.compressedSize = bytes.size.toLong()
                val crc = java.util.zip.CRC32()
                crc.update(bytes)
                entry.crc = crc.value
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }
}
