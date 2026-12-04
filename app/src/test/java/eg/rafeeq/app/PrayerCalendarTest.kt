package eg.rafeeq.app
import eg.rafeeq.app.prayer.*
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class PrayerCalendarTest {
    private fun day(d: String, m: String, y: String, tz: String, hijri: String, mid: Int?): JSONObject = JSONObject("""{"timings":{"Fajr":"05:09 (EET)","Dhuhr":"11:55 (EET)","Asr":"14:42 (EET)","Maghrib":"17:03 (EET)","Isha":"18:25 (EET)","Sunrise":"06:40 (EET)"},
      "date":{"readable":"$d Dec $y","gregorian":{"date":"$d-$m-$y"},"hijri":{"date":"$hijri"}},"meta":{"timezone":"$tz"${if (mid != null) ""","method":{"id":$mid,"name":"Egyptian General Authority of Survey"}""" else ""}}}""")
    private fun mk(tz: String, mid: Int?) = JSONObject().put("data", JSONArray(listOf(day("30", "11", "2026", tz, "19-06-1448", mid), day("01", "12", "2026", tz, "20-06-1448", mid), day("xx", "12", "2026", tz, "", mid))))
    private fun mk2(tz: String, mid: Int?) = JSONObject().put("data", JSONArray(listOf(day("01", "01", "2027", tz, "21-07-1448", mid), day("02", "01", "2027", tz, "22-07-1448", mid))))
    private val now = Instant.parse("2026-12-04T12:00:00Z")

    private fun run(name: String, lat: Double?, lon: Double?, city: String, resp: (Int) -> JSONObject?): JSONObject {
        val calls = JSONArray(); var n = 0
        val out: Any = try {
            JSONArray(runBlocking { PrayerCalendar.fetch(lat, lon, city, now) { url -> calls.put(url); resp(n++) } }.map { d ->
                JSONObject().put("dateKey", d.dateKey).put("timezone", d.timezone).put("timings", JSONObject(d.timings)).put("hijri", d.hijri).put("date", d.date)
                    .put("method", if (d.methodId != null) JSONObject().put("id", d.methodId).put("name", d.methodName) else JSONObject.NULL)
            })
        } catch (e: PrayerCalendarException) { "ERR:" + e.message }
        return JSONObject().put("name", name).put("calls", calls).put("out", out)
    }
    @Test fun matchesLegacyJs() {
        val actual = listOf(
            run("city", null, null, "Cairo") { if (it == 0) mk("Africa/Cairo", 5) else mk2("Africa/Cairo", 5) },
            run("gps", 30.04, 31.23, "Cairo") { if (it == 0) mk("Africa/Cairo", 5) else mk2("Africa/Cairo", 5) },
            run("nonegypt", null, null, "Cairo") { mk("Asia/Riyadh", 4) },
            run("zones", 30.0, 31.0, "Cairo") { if (it == 0) mk("Africa/Cairo", 5) else mk2("Asia/Riyadh", 4) },
            run("nomethod", 30.0, 31.0, "Cairo") { if (it == 0) mk("Africa/Cairo", null) else mk2("Africa/Cairo", null) },
            run("http", null, null, "Cairo") { null },
        )
        val expected = JSONArray(javaClass.getResource("/prayer_calendar_expected.json")!!.readText())
        for (i in actual.indices) assertEquals(expected.getJSONObject(i).getString("name"), canon(expected.getJSONObject(i)), canon(actual[i]))
    }
    /** Order-independent compare: sorts object keys. */
    private fun canon(o: Any?): String = when (o) {
        is JSONObject -> o.keys().asSequence().sorted().joinToString(",", "{", "}") { "\"$it\":" + canon(o.get(it)) }
        is JSONArray -> (0 until o.length()).joinToString(",", "[", "]") { canon(o.get(it)) }
        JSONObject.NULL, null -> "null"
        is String -> "\"$o\""
        else -> o.toString()
    }
}
