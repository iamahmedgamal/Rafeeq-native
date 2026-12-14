package eg.rafeeq.app
import eg.rafeeq.app.fx.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
class ExchangeRatesTest {
    private val doc = JSONObject(javaClass.getResource("/fx_cases.json")!!.readText())
    private val now = doc.getLong("now")
    /** 19 cases whose expected values came from running the legacy genehFx.js / exchangeRates.js in node. */
    @Test fun matchesLegacyJs() {
        val cases = doc.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val n = c.getString("name"); val s = c.getJSONObject("snapshot")
            assertEquals(n, c.getBoolean("valid"), ExchangeRates.validGeneh(s, now))
            val cs = ExchangeRates.cacheState(s, now)
            if (c.isNull("cache")) assertNull(n, cs) else assertEquals(n, c.getJSONObject("cache").getBoolean("fresh"), cs!!.fresh)
            val norm = ExchangeRates.normalizeResponse(JSONObject().put("snapshot", s).put("stale", true).put("retryAtMs", 5), now)
            assertEquals(n, !c.isNull("norm"), norm != null)
            if (norm != null) assertTrue(norm.getBoolean("stale"))
        }
    }
    class Mem(var v: JSONObject?) : FxCache { override fun read() = v; override fun write(snapshotWithTs: JSONObject) { v = snapshotWithTs } }
    private fun snap(name: String) = doc.getJSONArray("cases").let { a -> (0 until a.length()).map { a.getJSONObject(it) }.first { it.getString("name") == name }.getJSONObject("snapshot") }
    private class Backend(val resp: JSONObject?, val tok: String? = "t") : FxBackend { var calls = 0; override suspend fun token() = tok; override suspend fun get(token: String?): JSONObject? { calls++; return resp } }
    // Loader behaviour follows freeApis.js loadExchangeRates; not run against JS (needs Firebase auth), so these are written from the source.
    @Test fun loader() = runBlocking {
        val b = Backend(null); val r = FxLoader.load(now, Mem(snap("ok")), b)!!
        assertTrue(r.fromCache && !r.stale); assertEquals(0, b.calls); assertEquals(50.1, r.usd!!, 0.0)
        val old = Mem(snap("old-cache")); val b2 = Backend(JSONObject().put("snapshot", snap("ok")))
        val r2 = FxLoader.load(now, old, b2)!!; assertFalse(r2.fromCache); assertEquals(1, b2.calls); assertEquals(now, old.v!!.getLong("ts"))
        val r3 = FxLoader.load(now, Mem(snap("old-cache")), Backend(null))!!; assertTrue(r3.fromCache && r3.stale)
        assertNull(FxLoader.load(now, Mem(null), Backend(null)))
        assertEquals("a guest with no token still gets the dollar for the home strip", 50.1, FxLoader.load(now, Mem(null), Backend(JSONObject().put("snapshot", snap("ok")), tok = null))!!.usd!!, 0.001)
        Unit
    }
}
