package eg.rafeeq.app
import eg.rafeeq.app.assistant.DmyTime
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
class DmyTimeTest {
    /**
 * Expected strings are the legacy dmyTime() output in node (Cairo time, DST months included) with the
 * date part moved to the app's one Arabic shape - «4 ديسمبر 2026 12:00 م» - by main's decision of
 * 19 Dec. The clock, the 12/24 boundary and the DST months are unchanged: a wrong hour still fails.
 */
    @Test fun matchesJs() {
        val a = JSONArray(javaClass.getResource("/dmy_cases.json")!!.readText())
        for (i in 0 until a.length()) { val r = a.getJSONArray(i); assertEquals(r.getLong(0).toString(), r.getString(1), DmyTime.format(r.getLong(0))) }
        assertEquals("", DmyTime.format(null))
    }
}
