package eg.rafeeq.app
import eg.rafeeq.app.ui.home.DateText
import org.junit.Assert.assertEquals
import org.junit.Test
class HijriApiTest {
    @Test fun matchesLegacyJs() {
        val expected = listOf(
    "20-06-1448" to "20 جمادى الآخرة 1448",
    "05-01-1448" to "5 محرم 1448",
    "1-12-1447" to "1 ذو الحجة 1447",
    "31-13-1448" to "31-13-1448",
    "00-00-1448" to "00-00-1448",
    "abc" to "abc",
    "" to "",
    "  19-6-1448 " to "19 جمادى الآخرة 1448",
    "20/06/1448" to "20/06/1448",
    "20-06-144" to "20-06-144"
        )
        for ((i, o) in expected) assertEquals(i, o, DateText.hijriApiToWords(i))
    }
}
