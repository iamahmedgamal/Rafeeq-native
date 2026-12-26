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

    /**
     * Every string literal a screen could print, with the line it starts on.
     *
     * The sweep walks the whole file, not one line at a time: a Kotlin raw string (`"""`) spans lines, and reading
     * line by line made its middle lines look like code, so a digit inside one was invisible to this guard (found
     * 22 Dec, the same day the guard was narrowed to literals). Comments and char literals are skipped, because a
     * KDoc quoting a date and a `'٠'` inside a conversion range are not text a person reads.
     */
    private fun printedLiterals(src: String): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        var i = 0
        var line = 1
        while (i < src.length) {
            val c = src[i]
            when {
                c == '\n' -> { line++; i++ }
                c == '/' && i + 1 < src.length && src[i + 1] == '/' -> {
                    while (i < src.length && src[i] != '\n') i++
                }
                c == '/' && i + 1 < src.length && src[i + 1] == '*' -> {
                    i += 2
                    while (i + 1 < src.length && !(src[i] == '*' && src[i + 1] == '/')) {
                        if (src[i] == '\n') line++
                        i++
                    }
                    i = minOf(i + 2, src.length)
                }
                c == '\'' -> {
                    i++
                    while (i < src.length && src[i] != '\'') {
                        if (src[i] == '\\') i++
                        if (i < src.length && src[i] == '\n') line++
                        i++
                    }
                    if (i < src.length) i++
                }
                src.startsWith("\"\"\"", i) -> {
                    val start = line
                    i += 3
                    val sb = StringBuilder()
                    while (i < src.length && !src.startsWith("\"\"\"", i)) {
                        if (src[i] == '\n') line++
                        sb.append(src[i]); i++
                    }
                    i = minOf(i + 3, src.length)
                    out.add(start to sb.toString())
                }
                c == '"' -> {
                    val start = line
                    i++
                    val sb = StringBuilder()
                    while (i < src.length) {
                        val d = src[i]
                        if (d == '\\' && i + 1 < src.length) { sb.append(src[i + 1]); i += 2; continue }
                        if (d == '"') { i++; break }
                        if (d == '\n') line++
                        sb.append(d); i++
                    }
                    out.add(start to sb.toString())
                }
                else -> i++
            }
        }
        return out
    }

    @Test fun noArabicIndicDigitsArePrinted() {
        val roots = listOf(File("src/main/java/eg/rafeeq"), File("app/src/main/java/eg/rafeeq")).filter { it.exists() }
        assertTrue("source tree not found from ${File(".").absolutePath}", roots.isNotEmpty())
        val offenders = ArrayList<String>()
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
                val rel = f.relativeTo(root).invariantSeparatorsPath
                if (converters.any { rel.endsWith(it) }) return@forEach
                // Comments are not output, and both kinds are skipped by the scanner itself; only a literal a
                // screen could print is examined, whether it sits on one line or inside a `"""` block.
                for ((line, lit) in printedLiterals(f.readText())) {
                    if (lit.contains("u0660") || lit.contains("u06F0")) continue
                    // A regex digit class is a conversion pattern, not text a screen shows.
                    if (lit.contains('-') && lit.all { it in arabicIndic || it == '-' || it == '[' || it == ']' }) continue
                    if (lit.any { it in arabicIndic }) { offenders.add("$rel:$line"); break }
                }
            }
        }
        assertEquals("Arabic-Indic digits outside the conversion tables: $offenders", 0, offenders.size)
    }

    @Test fun aDigitInsideAMultiLineRawStringIsStillCaught() {
        // The hole this closed (22 Dec): the sweep read one line at a time, so the middle of a `"""` block looked
        // like code and a digit inside it was invisible. The scanner must return that text, and a comment beside it
        // must not be returned at all.
        val src = listOf(
            "// ٢٤ ديسمبر is a date in a comment, not text a screen prints",
            "val kept = \"\"\"",
            "    الرسوم ١١٥ جنيه",
            "\"\"\"",
        ).joinToString("\n")
        val literals = printedLiterals(src).map { it.second }
        assertTrue("the raw string's own text is missing from $literals", literals.any { it.contains('١') })
        assertTrue("a comment was read as text: $literals", literals.none { it.contains("ديسمبر") })
    }

    @Test fun everyNumberGoesThroughTheOneHelper() {
        // The helper itself: Western out, and any Arabic-Indic input normalised.
        assertEquals("1234", eg.rafeeq.app.core.ArabicDigits.of(1234))
        assertEquals("1234", eg.rafeeq.app.core.ArabicDigits.of("١٢٣٤"))
        assertEquals("12.5%", eg.rafeeq.app.core.ArabicDigits.latinDigits("١٢٫٥٪"))
    }
}
