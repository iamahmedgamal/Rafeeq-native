package eg.rafeeq.app
import eg.rafeeq.app.ui.home.DateText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.util.Date
class DateTextTest {
    // Expected values produced by running legacy utils/dateFormat.js (node, Intl umalqura).
    private val cases = listOf(
        Triple("2026-11-28T10:00:00Z", "السبت 28/11/2026", "18 جمادى الآخرة 1448"),
        Triple("2026-12-04T12:00:00Z", "الجمعة 04/12/2026", "24 جمادى الآخرة 1448"),
        Triple("2026-12-04T22:30:00Z", "السبت 05/12/2026", "25 جمادى الآخرة 1448"),
        Triple("2027-03-09T08:00:00Z", "الثلاثاء 09/03/2027", "1 شوال 1448"),
        Triple("2026-06-16T01:00:00Z", "الثلاثاء 16/06/2026", "1 محرم 1448"),
        Triple("2027-01-01T21:59:00Z", "الجمعة 01/01/2027", "23 رجب 1448"),
    )
    @Test fun matchesLegacyJs() {
        for ((iso, line, hij) in cases) {
            val d = Date.from(Instant.parse(iso))
            assertEquals(iso, line, DateText.todayLine(d))
            assertEquals(iso, hij, DateText.hijriWords(d))
        }
    }
}
