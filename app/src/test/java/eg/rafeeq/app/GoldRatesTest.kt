package eg.rafeeq.app

import eg.rafeeq.app.fx.GoldBackend
import eg.rafeeq.app.fx.GoldCache
import eg.rafeeq.app.fx.GoldLoader
import eg.rafeeq.app.fx.GoldRates
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * The gold feed's conditions (main, 22 Dec 2026): a number shows only when the feed is current, competitive,
 * in the right unit, complete across 24/21/18 and the gold pound, internally consistent per seller and
 * plausible across karats. Anything else is no number at all.
 */
class GoldRatesTest {

    private val now = java.time.Instant.parse("2026-12-21T21:30:00Z").toEpochMilli()
    private val generated = "2026-12-21T21:00:28.514Z"

    /** Today's real feed, reduced to the four rows the screen shows, in the shape getdaleelak.com publishes. */
    private fun asset(id: String, buy: Double, sell: Double, unit: String = "EGP/g", market: String = "competitive",
                      state: String = "fresh", stale: Boolean = false, asOf: String = "2026-12-21",
                      sellers: JSONArray? = null): JSONObject = JSONObject()
        .put("id", id).put("unit", unit).put("market", market).put("asOf", asOf)
        .put("freshness", JSONObject().put("state", state).put("stale", stale))
        .put("directions", JSONObject()
            .put("buy", JSONObject().put("best", JSONObject().put("seller", "iSagha").put("value", buy)))
            .put("sell", JSONObject().put("best", JSONObject().put("seller", "Gold Net Trading (GNT)").put("value", sell))))
        // Two dealer rows with a normal spread: a dealer always buys from you below what it sells to you, which is
        // the condition the loader checks on every seller row.
        .put("sellers", sellers ?: JSONArray()
            .put(JSONObject().put("seller", "iSagha").put("buy", kotlin.math.min(buy, sell) - 5.0).put("sell", kotlin.math.max(buy, sell) + 5.0))
            .put(JSONObject().put("seller", "BTC").put("buy", kotlin.math.min(buy, sell) - 15.0).put("sell", kotlin.math.max(buy, sell) + 12.0)))

    private fun feed(
        generatedAt: String = generated,
        schemaVersion: Int = 1,
        assets: JSONArray = JSONArray()
            .put(asset("GOLD24K-EGP", 6548.5, 6512.88))
            .put(asset("GOLD21K-EGP", 5730.0, 5698.1))
            .put(asset("GOLD18K-EGP", 4911.5, 4954.0))
            .put(asset("GOLDPOUND-EGP", 45840.0, 45638.0, unit = "EGP")),
    ): JSONObject = JSONObject().put("schemaVersion", schemaVersion).put("generatedAt", generatedAt).put("assets", assets)

    private fun replaceAssets(feed: JSONObject, index: Int, replacement: JSONObject?): JSONObject {
        val assets = feed.getJSONArray("assets")
        val next = JSONArray()
        for (i in 0 until assets.length()) {
            if (i == index) { if (replacement != null) next.put(replacement) } else next.put(assets.getJSONObject(i))
        }
        return feed.put("assets", next)
    }

    @Test fun theAddressIsTheFeedItself() {
        // Absolute, on Daleelak's host: a relative path would be resolved against the deployment instead.
        assertEquals("https://getdaleelak.com/api/v1/feed.json", GoldRates.FEED_URL)
    }

    @Test fun acceptsAFeedThatHolds() {
        val snap = GoldRates.read(feed(), now)!!
        assertEquals(4, snap.quotes.size)
        assertEquals("2026-12-21", snap.asOf)
        val k24 = snap.quotes.first { it.id == "GOLD24K-EGP" }
        assertEquals(6548.5, k24.buy, 0.001)
        assertEquals(6512.88, k24.sell, 0.001)
        assertEquals(listOf("GOLD24K-EGP", "GOLD21K-EGP", "GOLD18K-EGP", "GOLDPOUND-EGP"), snap.quotes.map { it.id })
    }

    @Test fun rejectsAnOldFeed() {
        val dayOld = java.time.Instant.ofEpochMilli(now - 25 * 60 * 60 * 1000L).toString()
        assertNull(GoldRates.read(feed(generatedAt = dayOld), now))
        // Exactly at the window is still inside it.
        val inside = java.time.Instant.ofEpochMilli(now - 23 * 60 * 60 * 1000L).toString()
        assertNotNull(GoldRates.read(feed(generatedAt = inside), now))
    }

    @Test fun rejectsAFeedFromTheFuture() {
        assertNull(GoldRates.read(feed(generatedAt = java.time.Instant.ofEpochMilli(now + 60 * 60 * 1000L).toString()), now))
    }

    @Test fun rejectsAnotherSchemaVersion() {
        assertNull(GoldRates.read(feed(schemaVersion = 2), now))
    }

    @Test fun rejectsAStaleOrNonFreshAsset() {
        val stale = feed(assets = JSONArray()
            .put(asset("GOLD24K-EGP", 6548.5, 6512.88, stale = true))
            .put(asset("GOLD21K-EGP", 5730.0, 5698.1))
            .put(asset("GOLD18K-EGP", 4911.5, 4954.0))
            .put(asset("GOLDPOUND-EGP", 45840.0, 45638.0, unit = "EGP")))
        assertNull(GoldRates.read(stale, now))
        val notFresh = feed(assets = JSONArray()
            .put(asset("GOLD24K-EGP", 6548.5, 6512.88, state = "aging"))
            .put(asset("GOLD21K-EGP", 5730.0, 5698.1))
            .put(asset("GOLD18K-EGP", 4911.5, 4954.0))
            .put(asset("GOLDPOUND-EGP", 45840.0, 45638.0, unit = "EGP")))
        assertNull(GoldRates.read(notFresh, now))
    }

    @Test fun rejectsAFeedThatIsNotCompetitive() {
        val f = replaceAssets(feed(), 1, asset("GOLD21K-EGP", 5730.0, 5698.1, market = "reference"))
        assertNull(GoldRates.read(f, now))
    }

    @Test fun rejectsTheWrongUnit() {
        val f = replaceAssets(feed(), 0, asset("GOLD24K-EGP", 6548.5, 6512.88, unit = "EGP"))
        assertNull(GoldRates.read(f, now))
        // The gold pound is a whole pound, not a gram.
        val poundAsGram = replaceAssets(feed(), 3, asset("GOLDPOUND-EGP", 45840.0, 45638.0, unit = "EGP/g"))
        assertNull(GoldRates.read(poundAsGram, now))
    }

    @Test fun rejectsASellerQuotingBuyAboveItsOwnSell() {
        val bad = JSONArray()
            .put(JSONObject().put("seller", "iSagha").put("buy", 6600.0).put("sell", 6512.88))
        val f = replaceAssets(feed(), 0, asset("GOLD24K-EGP", 6548.5, 6512.88, sellers = bad))
        assertNull(GoldRates.read(f, now))
    }

    @Test fun rejectsAnEmptySellerList() {
        val f = replaceAssets(feed(), 2, asset("GOLD18K-EGP", 4911.5, 4954.0, sellers = JSONArray()))
        assertNull(GoldRates.read(f, now))
    }

    @Test fun rejectsAMissingKarat() {
        // 18k gone: three rows are not the price list, so none of them is shown.
        assertNull(GoldRates.read(replaceAssets(feed(), 2, null), now))
    }

    @Test fun rejectsKaratsThatDoNotAgreeWithEachOther() {
        // 21k at 0.95 of 24k is outside 0.82-0.93: one of the two rows is wrong and there is no telling which.
        val f = replaceAssets(feed(), 1, asset("GOLD21K-EGP", 6221.0, 5698.1))
        assertNull(GoldRates.read(f, now))
        val low = replaceAssets(feed(), 2, asset("GOLD18K-EGP", 4256.5, 4954.0))
        assertNull(GoldRates.read(low, now))
    }

    @Test fun rejectsRowsFromDifferentDays() {
        val f = replaceAssets(feed(), 3, asset("GOLDPOUND-EGP", 45840.0, 45638.0, unit = "EGP", asOf = "2026-12-20"))
        assertNull(GoldRates.read(f, now))
    }

    @Test fun rejectsNothingAtAll() {
        assertNull(GoldRates.read(null, now))
        assertNull(GoldRates.read(JSONObject(), now))
    }

    // --- the loader: one hour of cache, a failed read falls back only to a cache that still holds ---

    private class Mem(var v: JSONObject? = null) : GoldCache {
        override fun read() = v
        override fun write(snapshotWithTs: JSONObject) { v = snapshotWithTs }
    }

    private class Backend(private val resp: JSONObject?) : GoldBackend {
        var calls = 0
        override suspend fun token(): String? = null
        override suspend fun get(token: String?): JSONObject? { calls++; return resp }
    }

    @Test fun aFreshCacheIsUsedWithoutARead() = runBlocking {
        val cache = Mem(JSONObject(feed().toString()).put("ts", now - 10 * 60 * 1000L))
        val backend = Backend(feed())
        val r = GoldLoader.load(now, cache, backend)!!
        assertTrue(r.fromCache)
        assertFalse(r.stale)
        assertEquals(0, backend.calls)
        assertEquals(4, r.snapshot.quotes.size)
    }

    @Test fun anExpiredCacheIsReplacedByARead() = runBlocking {
        val cache = Mem(JSONObject(feed().toString()).put("ts", now - 2 * 60 * 60 * 1000L))
        val backend = Backend(feed())
        val r = GoldLoader.load(now, cache, backend)!!
        assertFalse(r.fromCache)
        assertEquals(1, backend.calls)
        assertEquals(now, cache.v!!.getLong("ts"))
    }

    @Test fun aFailedReadFallsBackToACacheThatStillHolds() = runBlocking {
        val cache = Mem(JSONObject(feed().toString()).put("ts", now - 2 * 60 * 60 * 1000L))
        val r = GoldLoader.load(now, cache, Backend(null))!!
        assertTrue(r.fromCache)
        assertTrue(r.stale)
        assertEquals(4, r.snapshot.quotes.size)
    }

    @Test fun aRejectedFeedIsNeverShownAndNeverCached() = runBlocking {
        assertNull(GoldLoader.load(now, Mem(null), Backend(null)))
        val cache = Mem(null)
        assertNull(GoldLoader.load(now, cache, Backend(feed(schemaVersion = 2))))
        assertNull(cache.v)
        // A cache whose feed has since aged out is not a fallback either: 24 hours is the feed's own rule.
        val old = Mem(JSONObject(feed(generatedAt = java.time.Instant.ofEpochMilli(now - 30 * 60 * 60 * 1000L).toString()).toString()).put("ts", now - 30 * 60 * 60 * 1000L))
        assertNull(GoldLoader.load(now, old, Backend(null)))
    }
}
