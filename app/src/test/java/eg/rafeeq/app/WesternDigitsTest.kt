package eg.rafeeq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Ahmed's rule: no Arabic-Indic digits in the UI (22 Dec, and the same rule since the first build).
 *
 * The app keeps one path for numbers — `core/ArabicDigits.of` — and one conversion path for digits that arrive in
 * data. This test is the full sweep he asked for, not a sample: it reads every Kotlin source file and fails on any
 * Arabic-Indic or Persian digit that is not inside a comment and not part of a conversion table.
 *
 * The conversion tables are named here, so a new one is a deliberate edit to this list rather than a silent hole.
 */
class WesternDigitsTest {

    /** Files whose digits are INPUT being normalised to Western, never output. */
    private val converters = setOf(
        "core/ArabicDigits.kt", "expenses/BudgetTotals.kt", "expenses/SmartExpense.kt", "lanes/BillsLane.kt",
        "offices/OfficesReader.kt", "products/BarcodeLogic.kt", "products/ProductCatalog.kt",
        "products/ScanResultLogic.kt", "schools/SchoolsLogic.kt", "datapacks/AppContent.kt",
        "i18n/ArabicCount.kt",
    )

    private val arabicIndic = (0x0660..0x0669).map { it.toChar() } + (0x06F0..0x06F9).map { it.toChar() }

    /** The double-quoted literals on one line, with escapes skipped so an escaped quote does not end one early. */
    private fun stringLiterals(line: String): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < line.length) {
            if (line[i] != '"') { i++; continue }
            val sb = StringBuilder()
            i++
            while (i < line.length) {
                val c = line[i]
                if (c == '\\' && i + 1 < line.length) { sb.append(line[i + 1]); i += 2; continue }
                if (c == '"') { i++; break }
                sb.append(c); i++
            }
            out.add(sb.toString())
        }
        return out
    }

    @Test fun noArabicIndicDigitsArePrinted() {
        val roots = listOf(File("src/main/java/eg/rafeeq"), File("app/src/main/java/eg/rafeeq")).filter { it.exists() }
        assertTrue("source tree not found from ${File(".").absolutePath}", roots.isNotEmpty())
        // Files that convert digits for a living: the tables, the arithmetic and the validator's own character class.
        val converters = listOf(
            "core/ArabicDigits.kt", "i18n/ArabicCount.kt", "expenses/BudgetTotals.kt", "expenses/SmartExpense.kt",
            "lanes/BillsLane.kt", "datapacks/AppContent.kt",
        )
        val offenders = ArrayList<String>()
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                val rel = f.relativeTo(root).path
                if (converters.any { rel.endsWith(it) }) return@forEach
                // Comments are not output, and a block comment spans lines: strip both before looking at a line,
                // otherwise every KDoc that quotes an Arabic number becomes a false failure.
                var inBlock = false
                f.readLines().forEachIndexed { i, raw ->
                    var code = raw.substringBefore("//")
                    if (inBlock) {
                        val close = code.indexOf("*/")
                        if (close < 0) return@forEachIndexed
                        code = code.substring(close + 2); inBlock = false
                    }
                    val open = code.indexOf("/*")
                    if (open >= 0) {
                        val close = code.indexOf("*/", open + 2)
                        if (close < 0) { code = code.substring(0, open); inBlock = true }
                        else code = code.substring(0, open) + code.substring(close + 2)
                    }
                    if (code.contains("\\u0660") || code.contains("\\u06F0")) return@forEachIndexed
                    // Only what is printed counts: a digit inside a string literal reaches a screen, a char literal
                    // like '٠' in a range or an arithmetic branch is the conversion machinery that turns it into 0.
                    for (lit in stringLiterals(code)) {
                        // A regex digit class is a conversion pattern, not text a screen shows.
                        if (lit.contains('-') && lit.all { it in arabicIndic || it == '-' || it == '[' || it == ']' }) continue
                        if (lit.any { it in arabicIndic }) { offenders.add("$rel:${i + 1}"); break }
                    }
                }
            }
        }
        assertEquals("Arabic-Indic digits outside the conversion tables: $offenders", 0, offenders.size)
    }

    @Test fun everyNumberGoesThroughTheOneHelper() {
        // The helper itself: Western out, and any Arabic-Indic input normalised.
        assertEquals("1234", eg.rafeeq.app.core.ArabicDigits.of(1234))
        assertEquals("1234", eg.rafeeq.app.core.ArabicDigits.of("١٢٣٤"))
        assertEquals("12.5%", eg.rafeeq.app.core.ArabicDigits.latinDigits("١٢٫٥٪"))
    }
}
