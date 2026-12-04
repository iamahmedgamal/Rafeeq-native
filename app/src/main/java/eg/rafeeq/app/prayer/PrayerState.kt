package eg.rafeeq.app.prayer

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.roundToLong

/** One cached prayer day: the legacy snapshot / calendar entry (dateKey yyyy-MM-dd, timings Fajr..Isha "HH:mm"). */
data class PrayerDay(val dateKey: String, val timings: Map<String, String>, val timezone: String? = null)

data class NextPrayer(val key: String, val label: String, val dateKey: String, val time: String, val at: Instant, val minsLeft: Long)
data class PrayerProgress(val nextLabel: String, val minsLeft: Long, val pct: Long)
data class DatedPrayerState(val todayKey: String, val timezone: String, val next: NextPrayer?, val progress: PrayerProgress?)

/** Port of worshipHelpers.js getDatedPrayerState + prayerCalendar.js localDateKey/prayerInstant/formatPrayerTime. */
object PrayerState {
    val PRAYERS = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر", "Maghrib" to "المغرب", "Isha" to "العشاء")

    fun localDateKey(now: Instant, tz: String): String = LocalDate.ofInstant(now, ZoneId.of(tz)).toString()

    private val TIME = Regex("^(\\d{2}):(\\d{2})")
    fun prayerInstant(dateKey: String, time: String?, tz: String = "Africa/Cairo"): Instant? {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)) return null
        val m = TIME.find(time ?: "") ?: return null
        val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
        if (h > 23 || mi > 59) return null
        return try { LocalDateTime.of(LocalDate.parse(dateKey), java.time.LocalTime.of(h, mi)).atZone(ZoneId.of(tz)).toInstant() } catch (e: Exception) { null }
    }

    /** «05:07 م» style: hour%12||12, padded to 5 chars, ص before noon, م after. */
    fun formatPrayerTime(value: String?): String {
        val m = Regex("^(\\d{1,2}):(\\d{2})").find(value ?: "") ?: return "—"
        val h = m.groupValues[1].toInt()
        if (h > 23 || m.groupValues[2].toInt() > 59) return "—"
        val clock = "${if (h % 12 == 0) 12 else h % 12}:${m.groupValues[2]}".padStart(5, '0')
        return "$clock ${if (h < 12) "ص" else "م"}"
    }

    fun state(snapshot: PrayerDay?, calendar: List<PrayerDay>?, now: Instant): DatedPrayerState {
        val tz = snapshot?.timezone ?: calendar?.firstOrNull { it.timezone != null }?.timezone ?: "Africa/Cairo"
        val todayKey = localDateKey(now, tz)
        val base = LocalDate.parse(todayKey)
        val near = listOf(-1L, 0L, 1L).map { base.plusDays(it).toString() }
        val days = LinkedHashMap<String, PrayerDay>()
        calendar?.forEach { if (it.timings.isNotEmpty() && it.dateKey in near) days[it.dateKey] = it }
        if (snapshot != null && snapshot.timings.isNotEmpty() && snapshot.dateKey in near) days[snapshot.dateKey] = snapshot
        val prayers = days.values.flatMap { d -> PRAYERS.mapNotNull { (k, label) ->
            val at = prayerInstant(d.dateKey, d.timings[k], d.timezone ?: tz) ?: return@mapNotNull null
            NextPrayer(k, label, d.dateKey, d.timings[k] ?: "", at, 0)
        } }.sortedBy { it.at }
        val upcoming = prayers.firstOrNull { it.at.isAfter(now) }
        val previous = prayers.lastOrNull { !it.at.isAfter(now) }
        val next = upcoming?.copy(minsLeft = ceil((upcoming.at.toEpochMilli() - now.toEpochMilli()) / 60000.0).toLong())
        val pct = if (next != null && previous != null)
            (100.0 * (now.toEpochMilli() - previous.at.toEpochMilli()) / (next.at.toEpochMilli() - previous.at.toEpochMilli())).let { Math.floor(it + 0.5).toLong() } else null
        return DatedPrayerState(todayKey, tz, next, if (pct != null && next != null) PrayerProgress(next.label, next.minsLeft, pct) else null)
    }

    /** dateFormat.js remainingAr */
    fun remainingAr(totalMinutes: Long): String {
        val t = maxOf(0, totalMinutes); val h = t / 60; val m = t % 60
        return if (h == 0L) "متبقي $m د" else if (m != 0L) "متبقي $h س و $m د" else "متبقي $h س"
    }
}
