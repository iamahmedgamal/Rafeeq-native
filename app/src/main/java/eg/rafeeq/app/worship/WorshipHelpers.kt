package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.YearMonth
import kotlin.math.ceil
import kotlin.math.roundToInt
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Port of src/utils/worshipHelpers.js: qibla bearing, the fasting reminder,
 * next-prayer and interval progress, the month log grid and the dated state the
 * prayer card renders. Field-for-field with the legacy return shapes.
 */
object WorshipHelpers {
    private val KAABA = 21.4225 to 39.8262
    private val DIRS get() = listOf(WorshipChrome.tr("شمال"), WorshipChrome.tr("شمال شرق"), WorshipChrome.tr("شرق"), WorshipChrome.tr("جنوب شرق"), WorshipChrome.tr("جنوب"), WorshipChrome.tr("جنوب غرب"), WorshipChrome.tr("غرب"), WorshipChrome.tr("شمال غرب"))

    data class Qibla(val degrees: Int, val dirLabel: String)

    fun calcQiblaAngle(lat: Double, lng: Double): Qibla {
        if (!lat.isFinite() || !lng.isFinite() || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
            return Qibla(0, DIRS[0])
        }
        val rad = Math.PI / 180.0
        val deg = 180.0 / Math.PI
        val dLng = rad * (KAABA.second - lng)
        val phi1 = rad * lat
        val phi2 = rad * KAABA.first
        val y = Math.sin(dLng) * Math.cos(phi2)
        val x = Math.cos(phi1) * Math.sin(phi2) - Math.sin(phi1) * Math.cos(phi2) * Math.cos(dLng)
        val bearing = ((Math.atan2(y, x) * deg + 360.0) % 360.0).roundToInt() % 360
        val dirLabel = DIRS[(bearing / 45.0).roundToInt() % 8]
        return Qibla(bearing, dirLabel)
    }

    data class FastingReminder(val kind: String, val title: String, val detail: String)

    /**
     * The MESSAGE path: what the app says the night before a fast, never on the day itself.
     *
     * A Monday or a Thursday gets nothing here (web parity, `src/utils/worshipHelpers.js` after Muse's 19 Dec
     * decision): one fast must not produce three of them in the same evening, so the eve notice, the day's home
     * line and the notification never name the same fast twice. The day itself is [fastingForDay]'s job.
     *
     * [afterMaghrib]: today's fast has ended at sunset, so a reminder naming
     * today's fast must not show. Eve
     * reminders for tomorrow («صيام غدًا الاثنين/الخميس», white-days eve) stay, and
     * a white day rolls to tomorrow's Hijri day number, which is what the
     * Hijri date already reads after Maghrib. Callers that cannot know the
     * Maghrib time leave it false and keep the old all-day behaviour.
     */
    fun getFastingReminder(hijriDateStr: String = "", now: Instant, zone: ZoneId? = null, unresolved: Boolean = false, afterMaghrib: Boolean = false): FastingReminder? {
        val parts = (hijriDateStr.ifBlank { "" }).split("-").map { it.toIntOrNull() ?: 0 }
        val hDay = parts.getOrElse(0) { 0 }
        val hMonth = parts.getOrElse(1) { 0 }
        // 0 = Sunday, matching Date.getDay()/getUTCDay() in the legacy code.
        val wd = if (zone != null) {
            LocalDate.parse(PrayerCalendar.localDateKey(now, zone)).dayOfWeek.value % 7
        } else {
            ZonedDateTime.ofInstant(now, ZoneId.systemDefault()).dayOfWeek.value % 7
        }

        // Unsettled month edge: say only that, never a Ramadan/Eid/fast claim (web parity).
        if (unresolved && (HijriEgypt.isUnsettledBoundary(hijriDateStr) || hDay <= 2 || hDay >= 28))
            return FastingReminder("boundary", WorshipChrome.tr("قد يكون اليوم أول الشهر أو آخره، راجع إعلان دار الإفتاء المصرية."), "")
        if (hMonth == 9) return FastingReminder("ramadan", WorshipChrome.tr("شهر رمضان المبارك"), WorshipChrome.tr("نسأل الله أن يتقبل صيامكم وقيامكم."))
        if (hMonth == 12 && hDay == 9 && !unresolved && !afterMaghrib) return FastingReminder("arafah", WorshipChrome.tr("صيام يوم عرفة"), WorshipChrome.tr("يكفّر السنة الماضية والباقية بإذن الله."))
        if ((hMonth == 12 && hDay in 10..13) || (hMonth == 10 && hDay >= 1 && (hDay <= 2 || (unresolved && hDay <= 3)))) return null
        if (hMonth == 1 && hDay == 10 && !afterMaghrib) return FastingReminder("ashura", WorshipChrome.tr("صيام يوم عاشوراء"), WorshipChrome.tr("يكفّر السنة الماضية، ويُستحب صيام تاسوعاء أو الحادي عشر معه."))
        // After Maghrib on Tasua the fast named first has ended; dropping it
        // lets the home line name tomorrow's Ashura instead.
        if (hMonth == 1 && hDay == 9 && !afterMaghrib) return FastingReminder("ashura", WorshipChrome.tr("تاسوعاء (وغدًا عاشوراء)"), WorshipChrome.tr("فرصة لصيام يومي تاسوعاء وعاشوراء."))
        if (hDay == 13 || hDay == 14 || hDay == 15) {
            // 13/14 evening: tomorrow is still a white day and the Hijri date
            // has already rolled, so name tomorrow's day. 15 evening: the
            // white days are over — fall through, an eve reminder may apply.
            if (!afterMaghrib || hDay < 15) {
                val shownDay = if (afterMaghrib) hDay + 1 else hDay
                return FastingReminder("white", WorshipChrome.tr("الأيام البيض ({day} هجرياً)", mapOf("day" to (shownDay))), WorshipChrome.tr("من صيام ثلاثة أيام من كل شهر، كصيام الدهر."))
            }
        }
        if (hDay == 12) return FastingReminder("white", WorshipChrome.tr("غدًا بداية الأيام البيض (13 هجرياً)"), WorshipChrome.tr("ذكّر نفسك بصيام 13 و14 و15 من الشهر الهجري."))
        if (wd == 0 || wd == 3) {
            return FastingReminder("sunnah", if (wd == 0) WorshipChrome.tr("غدًا الاثنين") else WorshipChrome.tr("غدًا الخميس"), WorshipChrome.tr("سُنة مستحبة — انوِ الصيام قبل الفجر."))
        }
        return null
    }

    /**
     * The CARD path: what the screen says about the day the person is living.
     *
     * The mirror of the web's `fastingForDay`: a dated fast or an eve notice wins as-is; then an unsettled day
     * and an Eid day say nothing; then a Monday or a Thursday is named as today's fast, because a person opening
     * the app on that morning should not have to remember last night's notice.
     */
    fun fastingForDay(hijriDateStr: String = "", now: Instant, zone: ZoneId? = null, unresolved: Boolean = false, afterMaghrib: Boolean = false): FastingReminder? {
        getFastingReminder(hijriDateStr, now, zone, unresolved, afterMaghrib)?.let { return it }
        if (unresolved) return null
        val parts = hijriDateStr.split("-").map { it.toIntOrNull() ?: 0 }
        val hDay = parts.getOrElse(0) { 0 }
        val hMonth = parts.getOrElse(1) { 0 }
        if ((hMonth == 12 && hDay in 10..13) || (hMonth == 10 && hDay in 1..2)) return null
        val wd = if (zone != null) {
            LocalDate.parse(PrayerCalendar.localDateKey(now, zone)).dayOfWeek.value % 7
        } else {
            ZonedDateTime.ofInstant(now, ZoneId.systemDefault()).dayOfWeek.value % 7
        }
        if (wd != 1 && wd != 4) return null
        // The card names the day (Ahmed, 14 Dec: «صيام الاثنين» is clearer to a person standing in a day he knows
        // than «صيام اليوم»). Only the message path is web-literal; the card is the port's own wording.
        return FastingReminder("sunnah", if (wd == 1) WorshipChrome.tr("صيام الاثنين") else WorshipChrome.tr("صيام الخميس"), WorshipChrome.tr("سُنة مستحبة — انوِ الصيام قبل الفجر."))
    }

    data class NextPrayer(val key: String, val label: String, val time: String, val minsLeft: Int)

    private fun parseMins(hhmm: String?): Int? {
        val match = Regex("(\\d{1,2}):(\\d{2})").find(hhmm ?: "") ?: return null
        val hours = match.groupValues[1].toInt()
        val minutes = match.groupValues[2].toInt()
        return if (hours < 24 && minutes < 60) hours * 60 + minutes else null
    }

    fun getNextPrayer(
        timings: Map<String, String>?,
        now: Instant,
        tomorrowTimings: Map<String, String>? = timings,
        /**
         * The clock the day's timings are written in - the site's zone, not the phone's (main, 25 Dec). A traveller
         * whose phone is on Cairo and whose timings are Riyadh's was being told the next prayer an hour late. Null
         * means the caller has no site, and the device zone is the only honest answer left.
         */
        zone: ZoneId? = null,
    ): NextPrayer? {
        if (timings == null) return null
        val local = ZonedDateTime.ofInstant(now, zone ?: ZoneId.systemDefault())
        val cur = local.hour * 60 + local.minute
        for ((key, label) in PrayerCalendar.PRAYER_LIST) {
            val at = parseMins(timings[key])
            val raw = timings[key]
            if (at != null && raw != null && at > cur) return NextPrayer(key, label, raw, at - cur)
        }
        val fajr = parseMins(tomorrowTimings?.get("Fajr"))
        val rawFajr = tomorrowTimings?.get("Fajr")
        if (fajr != null && rawFajr != null) {
            return NextPrayer("Fajr", WorshipChrome.tr("الفجر"), rawFajr, (24 * 60 - cur) + fajr)
        }
        return null
    }

    /** The site's date for [now]; null [zone] falls back to the device zone, as [getNextPrayer] does. */
    fun formatDateKey(now: Instant, zone: ZoneId? = null): String =
        LocalDate.ofInstant(now, zone ?: ZoneId.systemDefault()).toString()

    data class MonthCell(val day: Int, val key: String, val done: Int, val total: Int = 5)
    data class MonthCalendar(val startWeekday: Int, val cells: List<MonthCell>)

    /** [month] is 0-based, like Date.getMonth(). */
    fun getMonthPrayerCalendar(log: Map<String, Map<String, Boolean>>, year: Int, month: Int): MonthCalendar {
        val first = LocalDate.of(year, month + 1, 1)
        val daysInMonth = YearMonth.of(year, month + 1).lengthOfMonth()
        val cells = (1..daysInMonth).map { d ->
            val key = "$year-${(month + 1).toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"
            val dayObj = log[key] ?: emptyMap()
            val done = PrayerCalendar.PRAYER_LIST.count { (k, _) -> dayObj[k] == true }
            MonthCell(d, key, done, 5)
        }
        return MonthCalendar(first.dayOfWeek.value % 7, cells)
    }

    data class IntervalProgress(
        val prevLabel: String,
        val nextLabel: String,
        val nextKey: String,
        val nextTime: String?,
        val minsLeft: Int,
        val pct: Int,
        val urgencyColor: String
    )

    fun urgencyColor(pct: Int?): String = when {
        pct == null -> "#10B981"
        pct >= 85 -> "#DC2626"
        pct >= 65 -> "#EA580C"
        pct >= 40 -> "#F59E0B"
        else -> "#10B981"
    }

    fun getPrayerIntervalProgress(
        timings: Map<String, String>?,
        now: Instant,
        tomorrowTimings: Map<String, String>? = timings,
        /** The site's clock; null falls back to the device zone, as [getNextPrayer] does. */
        zone: ZoneId? = null,
    ): IntervalProgress? {
        if (timings == null) return null
        val local = ZonedDateTime.ofInstant(now, zone ?: ZoneId.systemDefault())
        val cur = local.hour * 60 + local.minute
        val mins = PrayerCalendar.PRAYER_LIST.mapNotNull { (k, label) ->
            parseMins(timings[k])?.let { Triple(k, label, it) }
        }
        if (mins.isEmpty()) return null
        val nextIdx = mins.indexOfFirst { it.third > cur }
        val prev: Triple<String, String, Int>
        val next: Triple<String, String, Int>
        val elapsed: Int
        val total: Int
        if (nextIdx == -1) {
            prev = mins.last()
            val fajr = parseMins(tomorrowTimings?.get("Fajr")) ?: return null
            next = Triple("Fajr", WorshipChrome.tr("الفجر"), fajr)
            elapsed = cur - prev.third
            total = (1440 - prev.third) + next.third
        } else if (nextIdx == 0) {
            prev = mins.last()
            next = mins.first()
            elapsed = (1440 - prev.third) + cur
            total = (1440 - prev.third) + next.third
        } else {
            prev = mins[nextIdx - 1]
            next = mins[nextIdx]
            elapsed = cur - prev.third
            total = next.third - prev.third
        }
        val pct = if (total > 0) maxOf(0, minOf(100, (elapsed.toDouble() / total * 100).roundToInt())) else 0
        val minsLeft = maxOf(0, total - elapsed)
        val nextTime = if (nextIdx == -1) tomorrowTimings?.get("Fajr") else timings[next.first]
        return IntervalProgress(prev.second, next.second, next.first, nextTime, minsLeft, pct, urgencyColor(pct))
    }

    data class DatedPrayer(
        val key: String,
        val label: String,
        val dateKey: String,
        val time: String,
        val at: Instant,
        val minsLeft: Int? = null
    )

    data class Progress(val nextLabel: String, val minsLeft: Int, val pct: Int, val urgencyColor: String)
    data class DatedState(
        val todayKey: String,
        val timezone: String,
        val today: PrayerDay?,
        val next: DatedPrayer?,
        val progress: Progress?,
        val previousAt: Instant? = null
    )

    /**
     * The zone a place's day is reckoned in. An Egypt place always reckons in Africa/Cairo: a stale/foreign zone
     * stamped on its days shifted the home countdown by the zone difference (Asr 2:39 read as 12 minutes away at
     * 12:26 in Instinct's screenshot), while the widget clock showed the foreign zone's hour. Known foreign cities
     * keep their own zone untouched.
     *
     * A member, not a local inside getDatedPrayerState (main, 24 Dec): PrayerRefresh needs the same answer to decide
     * whether «today» is still today, and a local function cannot be reached from there.
     * Nullable on purpose: PrayerCalendar.zoneOf returns null for a blank or unparseable zone, and prayerInstant
     * already falls back to EGYPT for null.
     */
    fun zoneFor(day: PrayerDay, fallbackTimezone: String = "Africa/Cairo"): ZoneId? {
        val gov = day.gov.trim()
        val egypt = gov.split("·", "-", ",", "/").map { it.trim() }
            .any { it == "مصر" || it == "القاهرة" || it.equals("Egypt", true) || it.equals("Cairo", true) }
        return if (egypt) PrayerCalendar.EGYPT else PrayerCalendar.zoneOf(day.timezone ?: fallbackTimezone)
    }

    fun getDatedPrayerState(snapshot: PrayerDay?, calendar: List<PrayerDay>?, now: Instant): DatedState {
        val days = LinkedHashMap<String, PrayerDay>()
        val timezone = snapshot?.timezone?.takeIf { it.isNotBlank() }
            ?: calendar?.firstOrNull { !it.timezone.isNullOrBlank() }?.timezone
            ?: "Africa/Cairo"
        val todayKey = PrayerCalendar.localDateKey(now, PrayerCalendar.zoneOf(timezone))
        val date = LocalDate.parse(todayKey)
        val nearbyKeys = listOf(-1L, 0L, 1L).map { LocalDate.ofInstant(date.atStartOfDay(ZoneId.of("UTC")).toInstant().plusSeconds(it * 86400), ZoneId.of("UTC")).toString() }
        // One source per day: the calendar (the month fetch) wins over the
        // snapshot for the same date. The snapshot used to overwrite it, so a
        // stale snapshot from an earlier place/method could put one Fajr on
        // the home card while the worship rows read the calendar's another.
        // The snapshot remains the fallback for a day the calendar lacks.
        if (snapshot != null && snapshot.timings.isNotEmpty() && snapshot.dateKey in nearbyKeys) {
            days[snapshot.dateKey] = snapshot
        }
        if (calendar != null) {
            for (day in calendar) {
                if (day.timings.isNotEmpty() && day.dateKey in nearbyKeys) days[day.dateKey] = day
            }
        }
        val prayers = days.values.filter { HighLatitude.dayUsable(it) }.flatMap { day ->
            PrayerCalendar.PRAYER_LIST.mapNotNull { (key, label) ->
                val time = day.timings[key]
                val at = PrayerCalendar.prayerInstant(day.dateKey, time, zoneFor(day, timezone))
                if (time == null || at == null) null else DatedPrayer(key, label, day.dateKey, time, at)
            }
        }.sortedBy { it.at }
        val upcoming = prayers.firstOrNull { it.at.isAfter(now) }
        val previous = prayers.lastOrNull { !it.at.isAfter(now) }
        val next = upcoming?.let {
            it.copy(minsLeft = ceil((it.at.toEpochMilli() - now.toEpochMilli()).toDouble() / 60000.0).toInt())
        }
        // No previous prayer (no interval start) means no progress bar at
        // all: pct stays null and both bars hide, rather than drawing a
        // full or empty bar against an invented start.
        val pct = if (next != null && previous != null && previous.at.isBefore(next.at)) {
            (100.0 * (now.toEpochMilli() - previous.at.toEpochMilli()) / (next.at.toEpochMilli() - previous.at.toEpochMilli()))
                .roundToInt().coerceIn(0, 100)
        } else null
        val progress = if (next == null || pct == null) null else Progress(next.label, next.minsLeft ?: 0, pct, urgencyColor(pct))
        return DatedState(todayKey, timezone, days[todayKey], next, progress, previous?.at)
    }
}
