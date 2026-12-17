package eg.rafeeq.app
import eg.rafeeq.app.weather.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class WeatherSourceTest {
    class Mem : WeatherCache { var v: WeatherPayload? = null; override fun read() = v; override fun write(p: WeatherPayload) { v = p } }
    private fun ok(t: Double, c: Int) = JSONObject("""{"current":{"temperature_2m":$t,"weather_code":$c}}""")
    private val urls = mutableListOf<String>()
    private fun http(r: JSONObject?) = object : WeatherHttp { override suspend fun get(url: String): JSONObject? { urls += url; return r } }
    private fun resolver(city: String) = object : CityResolver { override suspend fun resolve(lat: Double, lng: Double): String { urls += "nominatim"; return city } }
    private fun go(lat: Double?, lng: Double?, city: String?, h: JSONObject?, c: Mem, rs: String = "", now: Long = 1000L) = runBlocking { Weather.fetchLocal(lat, lng, city, now, http(h), c, resolver(rs)) }
    // Expected values below come from running the legacy fetchLocalWeather in node (/tmp/wj/w.mjs) with the same mocks,
    // then re-read against the current wmoToArabic map in src/utils/freeApis.js (68-77 snow, 83-86 snow showers, 95+ thunderstorm).
    @Test fun matchesLegacyJs() {
        val c = Mem()
        var r = go(null, null, null, ok(23.5, 0), c)!!
        assertEquals(listOf(24, "سماء صافية", "القاهرة", "30.04,31.24", false, false), listOf(r.temp, r.label, r.city, r.coordTag, r.isGps, r.fromCache))
        assertEquals(listOf("https://api.open-meteo.com/v1/forecast?latitude=30.0444&longitude=31.2357&current=temperature_2m,weather_code&timezone=auto"), urls)
        urls.clear(); r = go(null, null, null, ok(30.0, 3), c)!!
        assertTrue(r.fromCache); assertEquals(24, r.temp); assertTrue(urls.isEmpty())
        c.v = null; urls.clear(); r = go(31.2, 29.9, "الإسكندرية", ok(-0.5, 45), c)!!
        assertEquals(listOf(0, "شبورة / ضباب", "الإسكندرية", "31.20,29.90", true), listOf(r.temp, r.label, r.city, r.coordTag, r.isGps))
        assertEquals("https://api.open-meteo.com/v1/forecast?latitude=31.2&longitude=29.9&current=temperature_2m,weather_code&timezone=auto", urls.single())
        urls.clear(); r = go(30.5, 31.5, null, ok(18.4, 61), c, "بنها")!!
        assertEquals(listOf(18, "أمطار خفيفة", "بنها", "30.50,31.50"), listOf(r.temp, r.label, r.city, r.coordTag))
        assertEquals(listOf("https://api.open-meteo.com/v1/forecast?latitude=30.5&longitude=31.5&current=temperature_2m,weather_code&timezone=auto", "nominatim"), urls)
        c.v = null; urls.clear(); r = go(30.0, 31.0, null, ok(18.6, 95), c, "")!!
        assertEquals(listOf(19, "عواصف رعدية", "موقعك الحالي", "30.00,31.00"), listOf(r.temp, r.label, r.city, r.coordTag))
        urls.clear(); r = go(30.0, 31.0, null, null, c)!!   // fresh cache for the same tag, no request
        assertTrue(r.fromCache); assertTrue(urls.isEmpty())
        urls.clear(); assertNull(go(10.0, 10.0, null, null, c))
        assertEquals(1, urls.size)
    }
    // Not run against JS: expired cache plus failed request returns the cache flagged stale (freeApis.js catch branch).
    @Test fun staleOnFailure() {
        val c = Mem(); go(null, null, null, ok(20.0, 0), c, now = 0L)
        val r = go(null, null, null, null, c, now = Weather.TTL_MS + 5)!!
        assertTrue(r.stale && r.fromCache); assertEquals(20, r.temp)
    }
    @Test fun wmo() { for ((k, v) in mapOf(0 to "سماء صافية", 1 to "غائم جزئياً", 3 to "غائم جزئياً", 4 to "شبورة / ضباب", 48 to "شبورة / ضباب", 49 to "أمطار خفيفة", 67 to "أمطار خفيفة", 68 to "ثلج", 77 to "ثلج", 78 to "زخات مطر", 82 to "زخات مطر", 83 to "زخات ثلج", 99 to "عواصف رعدية", -1 to "غائم جزئياً")) assertEquals(v, Weather.wmoToArabic(k)) }
}
