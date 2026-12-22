package eg.rafeeq.app.fx

import eg.rafeeq.app.core.Http
import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Gold prices from Daleelak's public feed - `getdaleelak.com/api/v1/feed.json`, the same source the website
 * reads in `rafeeq-web/src/utils/localGoldPreparation.js` (`LOCAL_GOLD_SOURCE`).
 *
 * Ahmed's rule for every number in this app: no number without a source (main, 22 Dec 2026). So the feed is
 * taken whole or not at all. If any part of it is stale, not competitive, in the wrong unit, missing a karat,
 * quoting a seller above its own buy price, or carrying karat ratios that do not hold, the feed is rejected
 * and the screen draws a plate with no number instead of a number nobody can stand behind.
 *
 * The values are dealer prices in Egyptian pounds, not a world price: `directions.buy` is what you pay to buy a
 * gram (the cheapest seller's offer) and `directions.sell` is what you get when you sell one (the best payer).
 */
object GoldRates {

    /** Absolute URL: [eg.rafeeq.app.core.HttpUrl] uses an absolute URL as it stands instead of prefixing the deployment. */
    const val FEED_URL = "https://getdaleelak.com/api/v1/feed.json"

    /** Versioned on purpose: a shape change needs a new key, not a stale cache read. */
    const val CACHE_KEY = "rafeeq_gold_cache_v1_daleelak"

    /** How long a cached feed is used before another read is attempted (the same hour the FX card keeps). */
    const val CACHE_TTL = 60 * 60 * 1000L

    /** The feed's own freshness window: anything generated longer ago than this is not a price, it is history. */
    private const val MAX_AGE = 24 * 60 * 60 * 1000L
    // Visible to GoldLoader, which shares the same "a little ahead of now" allowance.
    internal const val FUTURE = 5 * 60 * 1000L
    private const val MARKET = "competitive"
    private const val UNIT_PER_GRAM = "EGP/g"
    private const val UNIT_PER_POUND = "EGP"

    /** The four rows the screen shows, in this order, each with the unit the feed must quote it in. */
    class Karat(val id: String, val label: String, val unit: String)

    val ROWS = listOf(
        Karat("GOLD24K-EGP", "عيار 24", UNIT_PER_GRAM),
        Karat("GOLD21K-EGP", "عيار 21", UNIT_PER_GRAM),
        Karat("GOLD18K-EGP", "عيار 18", UNIT_PER_GRAM),
        Karat("GOLDPOUND-EGP", "الجنيه الذهب", UNIT_PER_POUND),
    )

    /** One accepted row: [buy] is what you pay, [sell] is what you get back. */
    data class Quote(val id: String, val label: String, val buy: Double, val sell: Double)

    /** An accepted feed. [asOf] is the day the sellers' prices belong to, which the screen prints beside them. */
    data class Snapshot(val quotes: List<Quote>, val asOf: String, val generatedAt: Long)

    private fun instant(v: Any?): Long? = (v as? String)?.let {
        try { java.time.Instant.parse(it).toEpochMilli() } catch (e: Exception) { null }
    }

    private fun positive(v: Any?): Double? = (v as? Number)?.toDouble()?.takeIf { it.isFinite() && it > 0 }

    /** The published best value of one direction (`buy` or `sell`) of one asset. */
    private fun best(asset: JSONObject, side: String): Double? =
        positive(asset.optJSONObject("directions")?.optJSONObject(side)?.optJSONObject("best")?.opt("value"))

    /**
     * Karat ratios (main, 22 Dec): 21k is 0.82-0.93 of 24k and 18k is 0.68-0.80 of it. Checked on both
     * directions, because a feed whose karats disagree with each other is not a price list - one of the rows
     * is wrong and there is no way to tell which. Today's feed sits at 0.875 and 0.75.
     */
    fun karatRatiosPlausible(perKarat: Map<String, Double>): Boolean {
        val k24 = perKarat["GOLD24K-EGP"] ?: return false
        val k21 = perKarat["GOLD21K-EGP"] ?: return false
        val k18 = perKarat["GOLD18K-EGP"] ?: return false
        if (k24 <= 0) return false
        val r21 = k21 / k24
        val r18 = k18 / k24
        return r21 in 0.82..0.93 && r18 in 0.68..0.80
    }

    /**
     * The feed as a [Snapshot], or null when any condition fails. Null is the whole answer: a caller never
     * falls back to "the numbers we did get".
     */
    fun read(json: JSONObject?, now: Long): Snapshot? {
        if (json == null) return null
        if ((json.opt("schemaVersion") as? Number)?.toInt() != 1) return null
        val generated = instant(json.opt("generatedAt")) ?: return null
        if (generated > now + FUTURE || now - generated > MAX_AGE) return null
        val assets: JSONArray = json.optJSONArray("assets") ?: return null
        val byId = HashMap<String, JSONObject>()
        for (i in 0 until assets.length()) {
            val a = assets.optJSONObject(i) ?: continue
            val id = a.optString("id")
            if (id.isNotEmpty()) byId[id] = a
        }
        val quotes = ArrayList<Quote>(ROWS.size)
        var asOf: String? = null
        for (row in ROWS) {
            val a = byId[row.id] ?: return null
            if (a.optString("market") != MARKET) return null
            if (a.optString("unit") != row.unit) return null
            val freshness = a.optJSONObject("freshness") ?: return null
            // `opt` returns the JSON boolean false, not a Kotlin false: the identity check is the point.
            if (freshness.opt("stale") != false) return null
            if (freshness.optString("state") != "fresh") return null
            val buy = best(a, "buy") ?: return null
            val sell = best(a, "sell") ?: return null
            // Every listed seller must quote a buy at or below its own sell. The two published "best" values come
            // from different sellers, so this check is on the seller rows, not on the two bests.
            val sellers = a.optJSONArray("sellers") ?: return null
            if (sellers.length() == 0) return null
            for (i in 0 until sellers.length()) {
                val s = sellers.optJSONObject(i) ?: return null
                val sb = positive(s.opt("buy")) ?: return null
                val ss = positive(s.opt("sell")) ?: return null
                if (sb > ss) return null
            }
            val day = a.optString("asOf")
            // The day is printed beside the prices, so it has to be a real day near the feed's own
            // generation day (Cairo): an unparseable, future or long-past asOf would date a live-looking
            // price with a day nobody can stand behind. A week back stays allowed for a closed market;
            // the screen prints that day and the update time, so it never reads as today's.
            val dayDate = try { java.time.LocalDate.parse(day) } catch (e: Exception) { return null }
            val generatedDay = java.time.Instant.ofEpochMilli(generated)
                .atZone(java.time.ZoneId.of("Africa/Cairo")).toLocalDate()
            if (dayDate.isAfter(generatedDay.plusDays(1)) || dayDate.isBefore(generatedDay.minusDays(7))) return null
            if (asOf == null) asOf = day else if (asOf != day) return null
            quotes += Quote(row.id, row.label, buy, sell)
        }
        if (!karatRatiosPlausible(quotes.associate { it.id to it.buy })) return null
        if (!karatRatiosPlausible(quotes.associate { it.id to it.sell })) return null
        return Snapshot(quotes, asOf!!, generated)
    }
}

/** The one wiring of the gold feed: where it is cached and which endpoint answers. The feed is public. */
object GoldWiring {
    fun cache(store: KeyValueStore): GoldCache = object : GoldCache {
        override fun read(): JSONObject? =
            store.get(GoldRates.CACHE_KEY)?.let { runCatching { JSONObject(it) }.getOrNull() }

        override fun write(snapshotWithTs: JSONObject) {
            store.set(GoldRates.CACHE_KEY, snapshotWithTs.toString())
        }
    }

    // No account token here, on purpose (P0, 22 Dec): the feed is a PUBLIC endpoint on someone else's server, and
    // sending `auth.idToken()` to it handed every signed-in user's Firebase token to a third party - whoever reads
    // that server's logs could sign in as them. A public read is made without credentials.
    fun backend(http: Http): GoldBackend = object : GoldBackend {
        override suspend fun token(): String? = null

        override suspend fun get(token: String?): JSONObject? =
            http.getJson(GoldRates.FEED_URL, emptyMap())
    }
}

interface GoldCache { fun read(): JSONObject?; fun write(snapshotWithTs: JSONObject) }

interface GoldBackend { suspend fun token(): String?; suspend fun get(token: String?): JSONObject? }

/** What the screen holds: the accepted quotes, whether they came from the cache, and whether the read failed. */
data class GoldResult(val snapshot: GoldRates.Snapshot, val fromCache: Boolean, val stale: Boolean)

object GoldLoader {
    /**
     * A cached feed is used for an hour; after that the feed is read again, and a failed read falls back to the
     * cache only while the cache itself still passes [GoldRates.read] (its own 24-hour window decides).
     */
    suspend fun load(now: Long, cache: GoldCache, backend: GoldBackend): GoldResult? {
        val raw = cache.read()
        val cached = GoldRates.read(raw, now)
        val ts = (raw?.opt("ts") as? Number)?.toDouble()?.toLong()
        if (cached != null && ts != null && ts > 0 && ts <= now + GoldRates.FUTURE && now - ts < GoldRates.CACHE_TTL) {
            return GoldResult(cached, true, false)
        }
        return try {
            // The whole feed is cached as it arrived, plus the write time: a reduced copy would no longer answer
            // GoldRates.read, and the cache would silently never be used.
            val payload = backend.get(backend.token()) ?: throw IllegalStateException("gold_feed_unreachable")
            val fetched = GoldRates.read(payload, now) ?: throw IllegalStateException("gold_feed_invalid")
            cache.write(JSONObject(payload.toString()).put("ts", now))
            GoldResult(fetched, false, false)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            cached?.let { GoldResult(it, true, true) }
        }
    }
}
