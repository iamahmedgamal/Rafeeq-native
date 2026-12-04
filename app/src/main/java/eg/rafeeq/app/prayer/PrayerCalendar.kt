package eg.rafeeq.app.prayer

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Generated from utils/prayerCities.js (labels and governorate-capital coordinates). */
object PrayerCities {
    val LABELS: List<Pair<String, String>> = listOf(
        "Cairo" to "القاهرة",
        "Giza" to "الجيزة",
        "Alexandria" to "الإسكندرية",
        "Dakahlia" to "الدقهلية (المنصورة)",
        "Sharqia" to "الشرقية",
        "Gharbia" to "الغربية",
        "Menoufia" to "المنوفية",
        "Beheira" to "البحيرة",
        "Kafr El Sheikh" to "كفر الشيخ",
        "Qalyubia" to "القليوبية",
        "Damietta" to "دمياط",
        "Port Said" to "بورسعيد",
        "Ismailia" to "الإسماعيلية",
        "Suez" to "السويس",
        "Faiyum" to "الفيوم",
        "Beni Suef" to "بني سويف",
        "Minya" to "المنيا",
        "Asyut" to "أسيوط",
        "Sohag" to "سوهاج",
        "Qena" to "قنا",
        "Luxor" to "الأقصر",
        "Aswan" to "أسوان",
        "Red Sea" to "البحر الأحمر",
        "New Valley" to "الوادي الجديد",
        "Matrouh" to "مطروح",
        "North Sinai" to "شمال سيناء",
        "South Sinai" to "جنوب سيناء"
    )
    val COORDS: Map<String, Pair<Double, Double>> = mapOf(
        "Cairo" to ("30.0444".toDouble() to "31.2357".toDouble()),
        "Giza" to ("30.0131".toDouble() to "31.2089".toDouble()),
        "Alexandria" to ("31.2001".toDouble() to "29.9187".toDouble()),
        "Dakahlia" to ("31.0409".toDouble() to "31.3785".toDouble()),
        "Sharqia" to ("30.5877".toDouble() to "31.502".toDouble()),
        "Gharbia" to ("30.7865".toDouble() to "31.0004".toDouble()),
        "Menoufia" to ("30.5524".toDouble() to "31.0124".toDouble()),
        "Beheira" to ("31.0341".toDouble() to "30.4682".toDouble()),
        "Kafr El Sheikh" to ("31.1107".toDouble() to "30.9388".toDouble()),
        "Qalyubia" to ("30.466".toDouble() to "31.1848".toDouble()),
        "Damietta" to ("31.4165".toDouble() to "31.8133".toDouble()),
        "Port Said" to ("31.2653".toDouble() to "32.3019".toDouble()),
        "Ismailia" to ("30.5965".toDouble() to "32.2715".toDouble()),
        "Suez" to ("29.9668".toDouble() to "32.5498".toDouble()),
        "Faiyum" to ("29.3084".toDouble() to "30.8428".toDouble()),
        "Beni Suef" to ("29.0661".toDouble() to "31.0994".toDouble()),
        "Minya" to ("28.1099".toDouble() to "30.7503".toDouble()),
        "Asyut" to ("27.1783".toDouble() to "31.1859".toDouble()),
        "Sohag" to ("26.5591".toDouble() to "31.6948".toDouble()),
        "Qena" to ("26.1551".toDouble() to "32.716".toDouble()),
        "Luxor" to ("25.6872".toDouble() to "32.6396".toDouble()),
        "Aswan" to ("24.0889".toDouble() to "32.8998".toDouble()),
        "Red Sea" to ("27.2579".toDouble() to "33.8116".toDouble()),
        "New Valley" to ("25.439".toDouble() to "30.5586".toDouble()),
        "Matrouh" to ("31.3543".toDouble() to "27.2373".toDouble()),
        "North Sinai" to ("31.1316".toDouble() to "33.7984".toDouble()),
        "South Sinai" to ("28.2418".toDouble() to "33.6226".toDouble())
    )
    fun label(city: String?): String = LABELS.firstOrNull { it.first == city }?.second ?: city ?: ""
}

data class CalendarDay(val dateKey: String, val timezone: String, val timings: Map<String, String>, val hijri: String, val date: String, val methodId: Int?, val methodName: String?) {
    fun toPrayerDay() = PrayerDay(dateKey, timings, timezone)
}

class PrayerCalendarException(message: String) : Exception(message)

/** utils/prayerCalendar.js fetchPrayerCalendar. `http` returns the parsed JSON body, or null for a non-OK response. No network code here. */
object PrayerCalendar {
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
        val today0 = PrayerState.localDateKey(now, if (byGps) "UTC" else "Africa/Cairo").split("-")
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
        val today = PrayerState.localDateKey(now, tz)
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

/** HomeHub.jsx:172-175 prayerPlace and :188-190 hijriToday, as pure functions. */
object HomePrayerText {
    fun place(locationIsGps: Boolean, weatherIsGps: Boolean, weatherCoordMatches: Boolean, weatherCity: String?, gov: String?, city: String?): String =
        if (locationIsGps) {
            if (weatherIsGps && weatherCoordMatches && weatherCity != "موقعك الحالي" && !weatherCity.isNullOrEmpty()) weatherCity
            else if (!gov.isNullOrEmpty() && !Regex("GPS|موقعك الحالي").containsMatchIn(gov)) gov
            else "حسب موقع الجهاز"
        } else PrayerCities.label(if (!city.isNullOrEmpty()) city else gov)

    /** Cache date wins when it is today's; the device Umm al-Qura date otherwise. */
    fun hijri(cacheDateKey: String?, cacheHijri: String?, todayKey: String, device: String): String =
        if (cacheDateKey == todayKey && !cacheHijri.isNullOrEmpty()) eg.rafeeq.app.ui.home.DateText.hijriApiToWords(cacheHijri) else device
}
