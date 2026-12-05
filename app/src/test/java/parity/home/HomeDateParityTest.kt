package parity.home

import eg.rafeeq.app.ui.home.DateText
import eg.rafeeq.app.worship.WorshipDateFormat
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.Instant
import java.util.Date

/**
 * Home's date and countdown text against the legacy JavaScript. native/parity/home/gen.js runs the legacy
 * formatters (utils/dateFormat.js: weekdayAr, dmyTime, hijriWords, hijriApiToWords, remainingAr) over the same
 * inputs and writes app/src/test/resources/home/date-cases.json; every case is replayed here.
 */
class HomeDateParityTest {

    private fun fixture(): String {
        val roots = listOf("app/src/test/resources/home/date-cases.json", "src/test/resources/home/date-cases.json")
        val f = roots.map { File(it) }.firstOrNull { it.isFile }
            ?: error("fixture not found from " + File("").absolutePath)
        return f.readText()
    }

    private val root = JSONObject(fixture())

    @Test
    fun weekdayMatchesLegacy() {
        val cases = root.getJSONArray("dates")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val d = Date.from(Instant.parse(c.getString("iso")))
            assertEquals("weekday at " + c.getString("iso"), c.getString("weekday"), DateText.weekdayAr(d))
        }
    }

    @Test
    fun dmyMatchesLegacy() {
        val cases = root.getJSONArray("dates")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val d = Date.from(Instant.parse(c.getString("iso")))
            assertEquals("dmy at " + c.getString("iso"), c.getString("dmy"), DateText.dmy(d))
        }
    }

    @Test
    fun hijriWordsMatchLegacy() {
        val cases = root.getJSONArray("dates")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val d = Date.from(Instant.parse(c.getString("iso")))
            assertEquals("hijri at " + c.getString("iso"), c.getString("hijri"), DateText.hijriWords(d))
        }
    }

    @Test
    fun hijriApiToWordsMatchesLegacy() {
        val cases = root.getJSONArray("hijriApi")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            assertEquals("hijriApi " + c.getString("in"), c.getString("out"), DateText.hijriApiToWords(c.getString("in")))
        }
    }

    @Test
    fun remainingArMatchesLegacy() {
        val cases = root.getJSONArray("remaining")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            assertEquals("remaining " + c.getDouble("in"), c.getString("out"), WorshipDateFormat.remainingAr(c.getDouble("in").toInt()))
        }
    }
}
