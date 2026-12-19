package eg.rafeeq.app.fx

import org.json.JSONObject

/** Port of genehFx.js validGenehSnapshot, exchangeRates.js exchangeCacheState/normalizeExchangeResponse, freeApis.js loadExchangeRates. ISO-8601 timestamps only (what the backend sends). */
object ExchangeRates {
    val CODES = listOf("USD", "EUR", "SAR", "AED", "GBP", "KWD")
    private const val MAX_AGE = 96 * 60 * 60 * 1000L
    const val CACHE_TTL = 60 * 60 * 1000L
    private const val FUTURE = 5 * 60 * 1000L
    private val BANKS = setOf("misr", "nbe", "cib")

    private fun parse(v: Any?): Long? = (v as? String)?.let { try { java.time.Instant.parse(it).toEpochMilli() } catch (e: Exception) { null } }
    private fun positive(v: Any?) = v is Number && v.toDouble().let { it.isFinite() && it > 0 }
    private fun validTime(v: Any?, now: Long): Boolean { val t = parse(v) ?: return false; return t > 0 && t <= now + FUTURE && now - t <= MAX_AGE }

    fun validGeneh(v: JSONObject?, now: Long): Boolean {
        if (v == null || v.opt("source") != "geneh.app" || v.opt("sourceUrl") != "https://geneh.app" || v.opt("rateType") != "cbe-sell" || v.opt("base") != "EGP" || v.opt("precision") != "full" || (v.opt("providerDelayMs") as? Number)?.toDouble() != 3600000.0) return false
        if (!validTime(v.opt("updatedAt"), now) || !validTime(v.opt("fetchedAt"), now)) return false
        val rates = v.optJSONObject("rates"); val eff = v.optJSONObject("effectiveAt")
        if (!CODES.all { positive(rates?.opt(it)) && validTime(eff?.opt(it), now) }) return false
        val br = v.opt("bankRates")
        // JSON 0 can arrive as Integer, Long or Double depending on the parser;
        // `br != 0` alone let 0.0 through to the cast and rejected a valid snapshot.
        val brEmpty = br == null || br == JSONObject.NULL || br == false || br == "" ||
            (br is Number && br.toDouble() == 0.0)
        if (!brEmpty) {
            val b = br as? JSONObject
            if (b == null) return false
            if (!CODES.all { c ->
                val a = b.optJSONArray(c) ?: return@all false
                a.length() <= 3 && (0 until a.length()).all { i ->
                    val bank = a.optJSONObject(i)
                    bank != null && bank.opt("bank") in BANKS && positive(bank.opt("buy")) && positive(bank.opt("sell")) && bank.getDouble("buy") <= bank.getDouble("sell") && validTime(bank.opt("updatedAt"), now)
                }
            }) return false
        }
        val min = CODES.minOf { parse(eff!!.opt(it))!! }; val max = CODES.maxOf { parse(eff!!.opt(it))!! }
        return min == parse(v.opt("updatedAt")) && parse(v.opt("fetchedAt"))!! >= max - FUTURE
    }

    data class CacheState(val snapshot: JSONObject, val fresh: Boolean)

    /** `ts` is the cache write time, stored next to the snapshot like the JS cache. */
    fun cacheState(v: JSONObject?, now: Long): CacheState? {
        if (v == null || v.opt("source") != "geneh.app" || !validGeneh(v, now)) return null
        val ts = (v.opt("ts") as? Number)?.toDouble() ?: return null
        if (!ts.isFinite() || ts > now + FUTURE || ts <= 0) return null
        val next = parse(v.opt("nextUpdateAt"))
        val fresh = v.opt("stale") != true && now - ts < CACHE_TTL && (next == null || now < next)
        return CacheState(v, fresh)
    }

    fun normalizeResponse(json: JSONObject?, now: Long): JSONObject? {
        val s = json?.optJSONObject("snapshot") ?: return null
        if (s.opt("source") != "geneh.app" || !validGeneh(s, now)) return null
        return JSONObject(s.toString()).put("stale", json.opt("stale") == true).also { if (json.has("retryAtMs")) it.put("retryAtMs", json.get("retryAtMs")) }
    }
}

data class FxResult(val snapshot: JSONObject, val fromCache: Boolean, val stale: Boolean) {
    /** What the home strip reads. */
    val usd: Double? get() = snapshot.optJSONObject("rates")?.optDouble("USD")?.takeIf { it > 0 }

    /**
     * When the rate was published (the snapshot's `updatedAt`), not when we cached it. The strip prints the date
     * beside an old rate, and a rate with no date is a guess: the CBE publishes Sunday–Thursday, so every Saturday
     * the newest rate is already 48h old and the number alone would read as today's.
     */
    val updatedAt: Long? get() = (snapshot.opt("updatedAt") as? String)?.let {
        try { java.time.Instant.parse(it).toEpochMilli() } catch (e: Exception) { null }
    }
}
interface FxCache { fun read(): JSONObject?; fun write(snapshotWithTs: JSONObject) }
/** The rate is public information: a signed-in token is sent when there is one, and a guest asks without one — the home strip must show the dollar beside the weather for everyone. */
interface FxBackend { suspend fun token(): String?; suspend fun get(token: String?): JSONObject? }

object FxLoader {
    suspend fun load(now: Long, cache: FxCache, backend: FxBackend): FxResult? {
        val cached = ExchangeRates.cacheState(cache.read(), now)
        if (cached?.fresh == true) return FxResult(cached.snapshot, true, false)
        return try {
            val payload = ExchangeRates.normalizeResponse(backend.get(backend.token()), now) ?: throw IllegalStateException("fx_invalid_or_old_source")
            cache.write(JSONObject(payload.toString()).put("ts", now))
            FxResult(payload, false, payload.opt("stale") == true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            cached?.let { FxResult(it.snapshot, true, true) }
        }
    }
}
