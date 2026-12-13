package eg.rafeeq.app
import eg.rafeeq.app.assistant.DmyTime
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
class DmyTimeTest {
    /** Expected strings from legacy dmyTime() in node (Cairo time, DST months included). */
    @Test fun matchesJs() {
        val a = JSONArray(javaClass.getResource("/dmy_cases.json")!!.readText())
        for (i in 0 until a.length()) { val r = a.getJSONArray(i); assertEquals(r.getLong(0).toString(), r.getString(1), DmyTime.format(r.getLong(0))) }
        assertEquals("", DmyTime.format(null))
    }
}
