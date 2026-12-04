package eg.rafeeq.app
import eg.rafeeq.app.prayer.Fasting
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class FastingReminderTest {
    /** 420 combinations (20 Hijri strings x 7 weekdays x 3 timezone args), expected from the legacy JS in node with TZ=Africa/Cairo. */
    @Test fun matchesLegacyJs() {
        val a = JSONArray(javaClass.getResource("/fr_cases.json")!!.readText())
        for (i in 0 until a.length()) {
            val c = a.getJSONArray(i)
            val r = Fasting.reminder(c.getString(0), Instant.parse(c.getString(1)), if (c.isNull(2)) null else c.getString(2))
            assertEquals(c.toString(), if (c.isNull(3)) null else c.getString(3), r?.let { it.title + "|" + it.kind })
        }
    }
}
