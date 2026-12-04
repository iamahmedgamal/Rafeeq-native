package eg.rafeeq.app
import eg.rafeeq.app.ui.home.TodayData
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class TodayDataTest {
    /** 15 cases; expected values from the HomeHub.jsx:154-166 logic run in node with TZ=Africa/Cairo and the real FAMILY_VACCINES (stage ids exported to vaccine_stages.json). */
    @Test fun matchesLegacyJs() {
        val stages = TodayData.stages(javaClass.getResource("/vaccine_stages.json")!!.readText())
        val a = JSONArray(javaClass.getResource("/td_cases.json")!!.readText())
        val now = Instant.parse("2026-12-04T10:00:00Z")
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i); val n = c.getString("n"); val e = c.getJSONObject("exp")
            val med = TodayData.nextMed(c.getString("meds")); val trip = TodayData.nextTrip(c.getString("trips")); val vac = TodayData.nextVac(c.getString("mem"), stages, now)
            if (e.isNull("med")) assertEquals(n, null, med) else { assertEquals(n, e.getJSONObject("med").getString("name"), med!!.name); assertEquals(n, e.getJSONObject("med").optString("dose", ""), med.dose) }
            if (e.isNull("trip")) assertEquals(n, null, trip) else assertEquals(n, if (e.getJSONObject("trip").isNull("name")) null else e.getJSONObject("trip").getString("name"), trip!!.name)
            if (e.isNull("vac")) assertEquals(n, null, vac) else { assertEquals(n, e.getJSONObject("vac").getString("member"), vac!!.member); assertEquals(n, e.getJSONObject("vac").getInt("monthsLeft"), vac.monthsLeft) }
        }
    }
}
