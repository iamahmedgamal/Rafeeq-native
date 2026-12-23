package eg.rafeeq.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Ahmed's rule from 6 December: **Latin 0-9 everywhere in the app** - times, dates, prices, counters - with the
 * Mushaf page images as the only exception.
 *
 * The mirror gate flagged `lanes/AbroadLane.kt` for Arabic-Indic digits and the Arabic decimal separator (٠ ٩ ٫).
 * They are there on purpose: that line is the converter's *input filter*, which maps what an Arabic keyboard types
 * onto 0-9 and `.` - removing it would silently eat the amount, which is the bug the filter was written for.
 * Nothing in the file prints them. This test holds that line: every formatter pins Locale.US, and the filter is the
 * only place those characters may appear.
 */
class AbroadLaneDigitsTest {

    private val path = "src/main/java/eg/rafeeq/app/lanes/AbroadLane.kt"
    private val src = File(path).readText()
    private val lines = src.lines()

    @Test
    fun `every number formatter in the abroad lane prints Latin digits`() {
        val formatters = lines.filter { it.contains("String.format(") }
        assertTrue("expected the lane's price and rate formatters", formatters.size >= 4)
        formatters.forEach {
            assertTrue("formatter without Locale.US would print Arabic-Indic digits on an ar-EG phone: $it",
                it.contains("java.util.Locale.US"))
        }
        val dates = lines.filter { it.contains("DateTimeFormatter.ofPattern(") }
        assertTrue(dates.isNotEmpty())
        dates.forEach {
            assertTrue("date formatter without Locale.US: $it", it.contains("java.util.Locale.US"))
        }
    }

    @Test
    fun `Arabic-Indic digits appear only in the input filter that converts them`() {
        val withArabicDigits = lines.filter { line ->
            line.any { c -> c in '\u0660'..'\u0669' || c == '\u066B' }
        }
        assertEquals("only the converter's input filter may mention them", 1, withArabicDigits.size)
        assertTrue("and it must be the filter that maps them to 0-9 and a dot",
            withArabicDigits.single().contains("'٠'..'٩'") && withArabicDigits.single().contains("'.'"))
    }

    @Test
    fun `no string literal prints an Arabic-Indic digit`() {
        val literal = Regex("\"([^\"\\\\]|\\\\.)*\"")
        src.lines().forEach { line ->
            literal.findAll(line).forEach { m ->
                assertFalse("an Arabic-Indic digit inside a printed literal: ${m.value}",
                    m.value.any { c -> c in '\u0660'..'\u0669' })
            }
        }
    }
}
