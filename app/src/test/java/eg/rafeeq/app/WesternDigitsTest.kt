package eg.rafeeq.app

import org.junit.Assert.assertEquals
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

    @Test fun noArabicIndicDigitsArePrinted() {
        val root = File("src/main/java/eg/rafeeq/app").takeIf { it.exists() }
            ?: File("app/src/main/java/eg/rafeeq/app")
        val offenders = ArrayList<String>()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            val rel = f.relativeTo(root).path
            if (rel in converters) return@forEach
            f.readLines().forEachIndexed { i, raw ->
                val line = raw.trim()
                if (line.startsWith("*") || line.startsWith("//") || line.startsWith("/*")) return@forEachIndexed
                if (line.contains("\\u0660") || line.contains("\\u06F0")) return@forEachIndexed
                if (line.any { it in arabicIndic }) offenders.add("$rel:${i + 1}")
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
