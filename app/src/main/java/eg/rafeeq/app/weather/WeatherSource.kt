package eg.rafeeq.app.weather

import kotlinx.coroutines.CancellationException
import eg.rafeeq.app.i18n.HomeProfileChrome
import org.json.JSONObject
import java.util.Locale

/** Port of freeApis.js fetchLocalWeather, without the network and storage: a fetcher and a cache are passed in. */
data class WeatherPayload(val temp: Int, val label: String, val city: String, val coordTag: String, val isGps: Boolean, val ts: Long = 0L, val fromCache: Boolean = false, val stale: Boolean = false)

interface WeatherHttp { suspend fun get(url: String): JSONObject? } // null = non-OK or failure
interface WeatherCache { fun read(): WeatherPayload?; fun write(p: WeatherPayload) }
interface CityResolver { suspend fun resolve(lat: Double, lng: Double): String } // Nominatim reverse in the live build

object Weather {
    const val TTL_MS = 2 * 60 * 60 * 1000L
    // The label is shown on the home weather line, so it is chrome: the Arabic source is the dictionary key and the
    // English build reads English (Ahmed, 17 Dec 2026). The function keeps its name so callers do not move.
    fun wmoToArabic(code: Int) = HomeProfileChrome.tr(when {
        // A negative code is the "no data" sentinel; Muse's weather copy renders it as the neutral
        // «غائم جزئياً» (WeatherSourceTest.wmo pins that pair).
        code < 0 -> "غائم جزئياً"
        code == 0 -> "سماء صافية"
        code in 1..3 -> "غائم جزئياً"
        code <= 48 -> "شبورة / ضباب"
        code <= 67 -> "أمطار خفيفة"
        code <= 77 -> "ثلج"
        code <= 82 -> "زخات مطر"
        code <= 86 -> "زخات ثلج"
        code >= 95 -> "عواصف رعدية"
        else -> "تقلبات جوية"
    })
    private fun fixed2(d: Double) = String.format(Locale.ROOT, "%.2f", d)
    fun coordTag(lat: Double, lng: Double) = "${fixed2(lat)},${fixed2(lng)}"
    fun url(lat: Double, lng: Double) = "https://api.open-meteo.com/v1/forecast?latitude=${n(lat)}&longitude=${n(lng)}&current=temperature_2m,weather_code&timezone=auto"
    private fun n(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

    suspend fun fetchLocal(lat0: Double?, lng0: Double?, coordsCity: String?, nowMs: Long, http: WeatherHttp, cache: WeatherCache, resolver: CityResolver): WeatherPayload? {
        val hasCoords = lat0 != null && lng0 != null && lat0.isFinite() && lng0.isFinite() &&
            lat0 in -90.0..90.0 && lng0 in -180.0..180.0
        val lat = if (hasCoords) lat0!! else 30.0444
        val lng = if (hasCoords) lng0!! else 31.2357
        val tag = coordTag(lat, lng)
        val cached = cache.read()
        val same = cached != null && cached.coordTag == tag && cached.isGps == hasCoords
        if (cached != null && nowMs - cached.ts in 0 until TTL_MS && same) return cached.copy(fromCache = true)
        return try {
            val json = http.get(url(lat, lng)) ?: throw IllegalStateException("weather_http")
            val cur = json.optJSONObject("current")
            // Missing readings are missing, never 0° / «سماء صافية»: fail
            // the fetch into the stale same-place cache below, or null so
            // the caller hides the strip. Non-finite values (NaN/Infinity
            // from a malformed payload) count as missing too.
            val tempRaw = cur?.takeIf { it.has("temperature_2m") && !it.isNull("temperature_2m") }
                ?.optDouble("temperature_2m")?.takeIf { it.isFinite() }
                ?: throw IllegalStateException("weather_no_temp")
            if (tempRaw !in -90.0..60.0) throw IllegalStateException("weather_temp_range")
            val temp = Math.floor(tempRaw + 0.5).toInt()
            val code = cur?.takeIf { it.has("weather_code") && !it.isNull("weather_code") }
                ?.optDouble("weather_code")
                ?.takeIf { it.isFinite() && it % 1.0 == 0.0 && it in 0.0..99.0 }?.toInt()
                ?: throw IllegalStateException("weather_no_code")
            var city = if (hasCoords) (coordsCity?.takeIf { it.isNotEmpty() } ?: if (cached?.coordTag == tag) cached.city else "") else "القاهرة"
            if (hasCoords && city.isEmpty()) city = resolver.resolve(lat, lng)
            if (city.isEmpty()) city = if (hasCoords) "موقعك الحالي" else "القاهرة"
            WeatherPayload(temp, wmoToArabic(code), city, tag, hasCoords, nowMs).also { cache.write(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (same) cached!!.copy(fromCache = true, stale = true) else null
        }
    }
}
