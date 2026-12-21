package eg.rafeeq.app
import eg.rafeeq.app.core.AuthUser
import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import eg.rafeeq.app.fx.*
import eg.rafeeq.app.storage.MemoryStore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Home's dollar strip and the abroad screen used to carry their own copy of the FX wiring: same cache key,
 * same endpoint, same bearer rule. These tests pin the single wiring both screens now share, so a change to
 * one screen's rates cannot land without touching both.
 */
class FxWiringTest {
    private val doc = JSONObject(javaClass.getResource("/fx_cases.json")!!.readText())
    private val now = doc.getLong("now")
    private val validSnap: JSONObject =
        doc.getJSONArray("cases").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .first { it.getBoolean("valid") && ExchangeRates.cacheState(it.getJSONObject("snapshot"), now) != null }
            .getJSONObject("snapshot")

    private class FakeAuth(private val tok: String?) : AuthState {
        override val user: AuthUser? = null
        override suspend fun idToken() = tok
        override suspend fun signInWithGoogle(idToken: String) = false
        override suspend fun signOut(): Boolean = true
    }
    private class FakeHttp(private val resp: JSONObject?) : Http {
        var calls = 0; var lastPath: String? = null; var lastHeaders: Map<String, String> = emptyMap()
        override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? {
            calls++; lastPath = path; lastHeaders = headers; return resp
        }
        override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
    }

    @Test fun cacheUsesTheShippedKeyAndRoundTrips() {
        val store = MemoryStore()
        val cache = FxWiring.cache(store)
        assertNull(cache.read())
        val withTs = JSONObject(validSnap.toString()).put("ts", now)
        cache.write(withTs)
        assertEquals("rafeeq_fx_cache_v4_geneh", FxWiring.CACHE_KEY)
        assertEquals(setOf("rafeeq_fx_cache_v4_geneh"), store.keys())
        assertEquals(validSnap.getString("source"), cache.read()!!.getString("source"))
        assertEquals(now, cache.read()!!.getLong("ts"))
    }

    @Test fun cacheIgnoresGarbageInsteadOfCrashing() {
        val store = MemoryStore(mapOf(FxWiring.CACHE_KEY to "not json"))
        assertNull(FxWiring.cache(store).read())
    }

    @Test fun signedInAsksTheShippedPathWithABearerToken() = runBlocking {
        val http = FakeHttp(JSONObject().put("snapshot", validSnap))
        FxWiring.backend(http, FakeAuth("tok-123")).let { b ->
            b.get(b.token())
        }
        assertEquals("/api/ip?action=exchange_rates_geneh_v1", http.lastPath)
        assertEquals(mapOf("Authorization" to "Bearer tok-123"), http.lastHeaders)
    }

    @Test fun guestAsksWithoutAToken() = runBlocking {
        val http = FakeHttp(JSONObject().put("snapshot", validSnap))
        val backend = FxWiring.backend(http, FakeAuth(null))
        backend.get(backend.token())
        assertEquals(emptyMap<String, String>(), http.lastHeaders)
    }

    /** Both screens load through the same wiring: the second one reads what the first wrote, and the network is not asked twice. */
    @Test fun twoScreensShareOneCacheAndOneFetch() = runBlocking {
        val store = MemoryStore()
        val http = FakeHttp(JSONObject().put("snapshot", validSnap))
        val auth = FakeAuth("tok-123")
        val home = FxLoader.load(now, FxWiring.cache(store), FxWiring.backend(http, auth))
        val abroad = FxLoader.load(now, FxWiring.cache(store), FxWiring.backend(http, auth))
        assertNotNull(home); assertNotNull(abroad)
        assertEquals(1, http.calls)
        assertEquals(false, home!!.fromCache)
        assertEquals(true, abroad!!.fromCache)
        assertEquals(home.usd, abroad.usd)
    }
}
