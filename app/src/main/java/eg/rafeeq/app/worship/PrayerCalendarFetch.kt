package eg.rafeeq.app.worship

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Port of utils/prayerCalendar.js fetchPrayerCalendar (2-month request, GPS extra month, the same rejections and messages), checked against the legacy JS on 6 mocked scenarios by PrayerCalendarTest. Uses the lane's PrayerCities and PrayerCalendar. */
data class CalendarDay(val dateKey: String, val timezone: String, val timings: Map<String, String>, val hijri: String, val date: String, val methodId: Int?, val methodName: String?) {
    fun toPrayerDay() = PrayerDay(dateKey, timezone, timings, hijri, date, methodId, methodName.orEmpty())
}

class PrayerCalendarException(message: String) : Exception(message)

/** fetchPrayerCalendar. `http` returns the parsed JSON body, or null for a non-OK response. No network code here. */
object PrayerCalendarFetch {
    fun url(month: Int, year: Int, byGps: Boolean, lat: Double?, lon: Double?, city: String): String {
        val hasCoords = lat != null && lon != null
        val q = StringBuilder("month=$month&year=$year")
        if (!byGps) q.append("&method=5")
        if (hasCoords) q.append("&latitude=${num(lat!!)}&longitude=${num(lon!!)}") else q.append("&city=$city&country=Egypt")
        return "https://api.aladhan.com/v1/${if (hasCoords) "calendar" else "calendarByCity"}?$q"
    }
    /** JS String(number): 30.0444 -> "30.0444", 30.0 -> "30". */
    private fun num(d: Double) = if (d == Math.floor(d) && !d.isInfinite()) d.toLong().toString() else d.toString()

    suspend fun fetch(lat: Double?, lon: Double?, city: String = "Cairo", now: Instant, http: suspend (String) -> JSONObject?): List<CalendarDay> {
        var latitude = lat; var longitude = lon
        val byGps = latitude != null && longitude != null && latitude.isFinite() && longitude.isFinite()
        if (!byGps) PrayerCities.COORDS[city]?.let { latitude = it.first; longitude = it.second }
        val today0 = PrayerCalendar.localDateKey(now, java.time.ZoneId.of(if (byGps) "UTC" else "Africa/Cairo")).split("-")
        val year = today0[0].toInt(); val month = today0[1].toInt()
        val first = LocalDate.of(year, month, 1); val second = first.plusMonths(1)
        val hasCoords = latitude != null && longitude != null && latitude!!.isFinite() && longitude!!.isFinite()
        // JS fires both month requests before checking either response, so fetch first, parse after.
        suspend fun rawMonth(m: LocalDate): JSONObject? = http(url(m.monthValue, m.year, byGps, if (hasCoords) latitude else null, if (hasCoords) longitude else null, city))
        fun parseMonth(body0: JSONObject?): List<CalendarDay> {
            val body = body0 ?: throw PrayerCalendarException("Prayer calendar unavailable")
            val data = body.optJSONArray("data") ?: throw PrayerCalendarException("Invalid prayer calendar")
            val items = (0 until data.length()).map { data.optJSONObject(it) }
            if (!byGps && items.any { val tz = it?.optJSONObject("meta")?.optString("timezone").orEmpty(); tz.isNotEmpty() && tz != "Africa/Cairo" }) throw PrayerCalendarException("Prayer calendar returned a non-Egypt timezone")
            return items.map { day ->
                val parts = (day?.optJSONObject("date")?.optJSONObject("gregorian")?.optString("date") ?: "").split("-")
                val tz = day?.optJSONObject("meta")?.optString("timezone").orEmpty().ifEmpty { if (!byGps) "Africa/Cairo" else "" }
                try { if (tz.isEmpty()) error("missing"); ZoneId.of(tz) } catch (e: Exception) { throw PrayerCalendarException("Invalid prayer calendar timezone") }
                val meth = day?.optJSONObject("meta")?.optJSONObject("method")
                val mid = meth?.opt("id")?.let { (it as? Number)?.toInt() ?: (it as? String)?.toIntOrNull() }
                val timings = day?.optJSONObject("timings")?.let { t -> t.keys().asSequence().associateWith { k -> t.optString(k) } } ?: emptyMap()
                CalendarDay(
                    "${parts.getOrNull(2) ?: ""}-${parts.getOrNull(1) ?: ""}-${parts.getOrNull(0) ?: ""}", tz, timings,
                    day?.optJSONObject("date")?.optJSONObject("hijri")?.optString("date").orEmpty(),
                    day?.optJSONObject("date")?.optString("readable").orEmpty(),
                    mid, if (mid != null) meth?.optString("name").orEmpty() else null,
                )
            }.filter { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it.dateKey) }
        }
        val r1 = rawMonth(first); val r2 = rawMonth(second)
        val days = (parseMonth(r1) + parseMonth(r2)).toMutableList()
        if (days.map { it.timezone }.toSet().size != 1) throw PrayerCalendarException("Inconsistent prayer calendar timezone")
        val tz = days.firstOrNull()?.timezone?.takeIf { it.isNotEmpty() } ?: throw PrayerCalendarException("Empty prayer calendar")
        val today = PrayerCalendar.localDateKey(now, java.time.ZoneId.of(tz))
        if (byGps && days.none { it.dateKey == today }) {
            val t = today.split("-"); val extra = parseMonth(rawMonth(LocalDate.of(t[0].toInt(), t[1].toInt(), 1)))
            if (extra.any { it.timezone != tz }) throw PrayerCalendarException("Inconsistent prayer calendar timezone")
            days += extra
        }
        return days
    }
}

/** Source of prayer data for the home and the prayer screen. A fake is used in tests; the live one is not built yet. */
interface PrayerSource { suspend fun calendar(now: Instant): List<CalendarDay>? }

