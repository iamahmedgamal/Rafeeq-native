package eg.rafeeq.app
import eg.rafeeq.app.ui.home.TodayData
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
class TodayDataTest {
    /**
     * The trip line, from the same 15 cases the HomeHub.jsx logic produced in node. The medication and
     * vaccination lines those cases also carried left the home on 12 Dec 2026 with their sections.
     */
    @Test fun matchesLegacyJs() {
        val a = JSONArray(javaClass.getResource("/td_cases.json")!!.readText())
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i); val n = c.getString("n"); val e = c.getJSONObject("exp")
            val trip = TodayData.nextTrip(c.getString("trips"))
            if (e.isNull("trip")) assertEquals(n, null, trip)
            else assertEquals(n, if (e.getJSONObject("trip").isNull("name")) null else e.getJSONObject("trip").getString("name"), trip!!.name)
        }
    }
}
