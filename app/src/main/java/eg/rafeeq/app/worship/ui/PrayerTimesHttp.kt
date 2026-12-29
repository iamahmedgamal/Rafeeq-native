package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.core.Http
import eg.rafeeq.app.worship.AsrSchool
import eg.rafeeq.app.worship.HighLatitude
import eg.rafeeq.app.worship.HighLatitudeRule
import eg.rafeeq.app.worship.PrayerCities
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.PrayerTimesUrl
import org.json.JSONObject
import kotlinx.coroutines.CancellationException
import java.time.LocalDate
import java.time.YearMonth

/**
 * Live AlAdhan fetch over the shared Http seam (core/Services.kt). Same two months the legacy requests,
 * and the same rejections: a non-Egypt timezone in manual mode, or a calendar that mixes zones, is a failure.
 */
class HttpPrayerTimesSource(private val http: Http, private val byGps: Boolean = false, private val lat: Double? = null, private val lng: Double? = null, private val method: Int? = null, private val asrSchool: AsrSchool = AsrSchool.SHAFI, private val hlRule: HighLatitudeRule = HighLatitudeRule.SEVENTH) : PrayerTimesSource {

    override suspend fun month(city: String?, year: Int, month: Int): List<PrayerDay>? {
        val nextMonth = if (month == 12) 1 else month + 1
        val nextYear = if (month == 12) year + 1 else year
        // The provider gave nothing for the current month: the phone computes both months itself (localMonth)
        // instead of leaving the screen with no times. A provider answer for the current month is never mixed with
        // computed days, so a failed next month stays empty exactly as before.
        unreachable = false
        val first = fetch(city, year, month)
            ?: return if (!unreachable) null
                else localMonth(city, year, month)?.let { it + (localMonth(city, nextYear, nextMonth) ?: emptyList()) }
        val second = fetch(city, nextYear, nextMonth) ?: emptyList()
        val days = first + second
        if (days.isEmpty()) return null
        val zones = days.mapNotNull { it.timezone?.takeIf { z -> z.isNotBlank() } }.toSet()
        if (zones.size > 1) return null
        // Above the polar circle the provider's Fajr/Isha can be a placeholder on the same minute
        // as another prayer. The chosen rule fills them; a day it cannot fill carries a warning
        // and is never scheduled (HighLatitude.kt). Asr's shadow factor rides along so the
        // nearest-latitude day recomputes Asr on the person's own school.
        val coords = if (lat != null && lng != null) lat to lng else PrayerCities.coordsOf(city ?: "Cairo")
        return HighLatitude.applyToDays(
            days.sortedBy { it.dateKey }, coords?.first, coords?.second, hlRule, asrSchool.shadowFactor
        )
    }

    /** True when the last fetch got no answer at all (no signal, timeout), as opposed to an answer it rejected. */
    private var unreachable = false

    private suspend fun fetch(city: String?, year: Int, month: Int): List<PrayerDay>? {
        val url = PrayerTimesUrl.calendarUrl(city, byGps, lat, lng, year, month, method, asrSchool) ?: return null
        // No signal, a dropped connection or a timeout is a missing month, not a crash: the screen already treats a
        // null month as "could not load" and keeps the cached times it has.
        val payload = try {
            http.getJson(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: run { unreachable = true; return null }
        val data = payload.optJSONArray("data") ?: return null
        val requested = YearMonth.of(year, month)
        val days = ArrayList<PrayerDay>(data.length())
        val dates = HashSet<LocalDate>()
        for (i in 0 until data.length()) {
            val day = data.optJSONObject(i) ?: return null
            val parsed = parseDay(day) ?: return null
            val date = runCatching { LocalDate.parse(parsed.dateKey) }.getOrNull() ?: return null
            // Never accept a different month's timings or two answers for the same day.
            if (YearMonth.from(date) != requested || !dates.add(date)) return null
            val zone = PrayerCalendar.zoneOf(parsed.timezone)
            // An Egypt governorate has a known zone even if the provider omitted it. A coordinate
            // request can be anywhere: never let its missing/invalid timezone fall through to Cairo.
            if (byGps && zone == null) return null
            if (!byGps && parsed.timezone != null && zone != PrayerCalendar.EGYPT) return null
            days += parsed.copy(timezone = (zone ?: PrayerCalendar.EGYPT).id)
        }
        return days.takeIf { it.isNotEmpty() }
    }

    /**
     * The provider did not answer (no signal, a timeout, a refused request). An Egyptian city, or coordinates that
     * ask for the Survey Authority method, is computed on the phone with the same angles (LocalPrayerTimes) rather
     * than leaving the person with no times at all. A coordinate pick abroad with another country's method stays a
     * missing month: computing it with Egypt's angles would be a wrong time, and a wrong time is worse than none.
     */
    private fun localMonth(city: String?, year: Int, month: Int): List<PrayerDay>? {
        val egyptianMethod = if (byGps) method == eg.rafeeq.app.worship.LocalPrayerTimes.METHOD_ID else (method == null || method == eg.rafeeq.app.worship.LocalPrayerTimes.METHOD_ID)
        if (!egyptianMethod) return null
        val coords = if (byGps) (if (lat != null && lng != null) lat to lng else null) else PrayerCities.coordsOf(city ?: "Cairo")
        coords ?: return null
        return eg.rafeeq.app.worship.LocalPrayerTimes.month(coords.first, coords.second, YearMonth.of(year, month), PrayerCalendar.EGYPT, asrSchool.shadowFactor.toDouble(), city.orEmpty())
            .takeIf { it.isNotEmpty() }
    }

    private fun parseDay(day: JSONObject): PrayerDay? {
        val dateObj = day.optJSONObject("date")
        val gregorian = dateObj?.optJSONObject("gregorian")?.optString("date").orEmpty()
        val parts = gregorian.split("-")
        if (parts.size != 3) return null
        val dateKey = "${parts[2]}-${parts[1]}-${parts[0]}"
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)) return null
        val timingsObj = day.optJSONObject("timings") ?: return null
        val timings = LinkedHashMap<String, String>()
        // Six rows from the API, sunrise included (Worship.jsx:800 prayerNames, not :801 fardNames).
        for ((key, _) in PrayerCalendar.TIMES_LIST) {
            val value = timingsObj.optString(key)
            if (value.isNotBlank()) timings[key] = value
        }
        val meta = day.optJSONObject("meta")
        val method = meta?.optJSONObject("method")
        return PrayerDay(
            dateKey = dateKey,
            timezone = meta?.optString("timezone")?.takeIf { it.isNotBlank() },
            timings = timings,
            hijri = dateObj?.optJSONObject("hijri")?.optString("date").orEmpty(),
            date = dateObj?.optString("readable").orEmpty(),
            methodId = method?.optInt("id"),
            methodName = method?.optString("name").orEmpty()
        )
    }
}
