package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Port of src/utils/prayerCalendar.js. Edge cases follow the legacy file exactly:
 * a two-digit hour is required for a prayer instant, a one- or two-digit hour is
 * accepted when formatting, and the wall-clock conversion goes through the zone.
 */
object PrayerCalendar {
    val PRAYER_KEYS = Prayers.KEYS
    /**
     * Worship.jsx:800. The times card lists six rows, sunrise among them; Worship.jsx:801 fardNames is the five
     * that are prayed, and that shorter list is what the "x / 5 فروض" tracker counts. The port had only the five
     * and used them for both, so الشروق disappeared from the times card.
     */
    val TIMES_LIST get() = Prayers.KEYS_WITH_SUNRISE.map { it to WorshipChrome.tr(Prayers.arabicOf(it)) }

    val PRAYER_LIST get() = Prayers.KEYS.map { it to WorshipChrome.tr(Prayers.arabicOf(it)) }
    val EGYPT: ZoneId = ZoneId.of("Africa/Cairo")

    private val DATE_KEY = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val TIME_HEAD = Regex("^(\\d{2}):(\\d{2})")

    fun localDateKey(now: Instant, zone: ZoneId?): String =
        LocalDate.ofInstant(now, zone ?: ZoneId.systemDefault()).toString()

    fun prayerInstant(dateKey: String, time: String?, zone: ZoneId? = EGYPT): Instant? {
        if (!DATE_KEY.matches(dateKey)) return null
        val match = TIME_HEAD.find(time ?: "") ?: return null
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2].toInt()
        // Above the polar circle in summer the sunset is after midnight: Maghrib 24:03 means
        // 00:03 tomorrow (prayerCalendar.js). Rejecting it dropped that prayer from the
        // scheduler and the next-prayer state entirely.
        if (hour > 47 || minute > 59) return null
        return try {
            LocalDateTime.of(LocalDate.parse(dateKey).plusDays((hour / 24).toLong()), LocalTime.of(hour % 24, minute))
                .atZone(zone ?: EGYPT)
                .toInstant()
        } catch (e: Exception) {
            null
        }
    }

    /** Minutes on the day's own clock, or null when the value is not a time this file can read. */
    private val TIME_MINUTES = Regex("^(\\d{1,2}):([0-5]\\d)(?:\\s.*)?$")

    private fun minutesOf(value: String?): Int? {
        val m = TIME_MINUTES.find((value ?: "").trim()) ?: return null
        val hour = m.groupValues[1].toInt()
        if (hour > 47) return null
        return hour * 60 + m.groupValues[2].toInt()
    }

    /**
     * The days still ahead. The day ends at 23:59 as it always has - this is the DISPLAY rule (PrayerScheduler says so),
     * so dropping today's card at Isha time would blank the times screen every evening - or at its own last time when
     * that is later: a high-latitude day can carry Maghrib or Isha like 24:30, a real time on the next morning, and
     * dropping the day at 23:59 hid that Isha from the next-prayer state while it was still ahead.
     */
    fun upcomingPrayerDays(days: List<PrayerDay>, now: Instant): List<PrayerDay> =
        days.filter { day ->
            val last = day.timings.values.mapNotNull { minutesOf(it) }.maxOrNull() ?: 0
            val endMinutes = maxOf(last, 23 * 60 + 59)
            val end = prayerInstant(
                day.dateKey,
                "%02d:%02d".format(java.util.Locale.ROOT, endMinutes / 60, endMinutes % 60),
                zoneOf(day.timezone)
            )
            end != null && end.isAfter(now)
        }.sortedBy { it.dateKey }.take(7)

    fun formatPrayerTime(value: String?, lang: String = "ar", key: String? = null): String {
        val match = Regex("^(\\d{1,2}):(\\d{2})").find(value ?: "") ?: return "—"
        val hour = match.groupValues[1].toInt() % 24
        val minute = match.groupValues[2]
        if (match.groupValues[1].toInt() > 47 || minute.toInt() > 59) return "—"
        val h12 = hour % 12
        val clock = "${if (h12 == 0) 12 else h12}:$minute"
        if (lang == "en") return "$clock ${if (hour < 12) "AM" else "PM"}"
        // No zero padding (prayerCalendar.js:132, Muse 17 Dec): «4:52 ص», not «04:52 ص».
        // Every time reads «ص» or «م» and nothing else (Ahmed, 19 Dec). Dhuhr used to say «ظهرًا» because 11:52 is
        // before noon and «ص» reads wrong on its own — but a list where five rows say ص/م and one says «ظهرًا» reads
        // as an inconsistency, and he asked for one form. Consistency wins: «11:52 ص».
        val meridiem = if (hour < 12) WorshipChrome.tr("ص") else WorshipChrome.tr("م")
        return clock + " " + meridiem
    }

    val PRAYER_METHODS_AR get() = mapOf(
        0 to WorshipChrome.tr("الشيعة الإثنا عشرية"), 1 to WorshipChrome.tr("جامعة كراتشي"), 2 to WorshipChrome.tr("الجمعية الإسلامية لأمريكا الشمالية (ISNA)"),
        3 to WorshipChrome.tr("رابطة العالم الإسلامي"), 4 to WorshipChrome.tr("أم القرى بمكة المكرمة"), 5 to WorshipChrome.tr("الهيئة المصرية العامة للمساحة"),
        7 to WorshipChrome.tr("جامعة طهران"), 8 to WorshipChrome.tr("منطقة الخليج"), 9 to WorshipChrome.tr("الكويت"), 10 to WorshipChrome.tr("قطر"), 11 to WorshipChrome.tr("سنغافورة"),
        12 to WorshipChrome.tr("فرنسا"), 13 to WorshipChrome.tr("تركيا"), 14 to WorshipChrome.tr("روسيا"), 15 to WorshipChrome.tr("لجنة الرؤية الشرعية"), 16 to WorshipChrome.tr("دبي"),
        17 to WorshipChrome.tr("ماليزيا"), 18 to WorshipChrome.tr("تونس"), 19 to WorshipChrome.tr("الجزائر"), 20 to WorshipChrome.tr("إندونيسيا"), 21 to WorshipChrome.tr("المغرب"), 22 to WorshipChrome.tr("البرتغال (لشبونة)"),
        23 to WorshipChrome.tr("الأردن (وزارة الأوقاف)")
    )

    fun prayerMethodLabel(methodId: Int?): String =
        methodId?.let { PRAYER_METHODS_AR[it] } ?: ""

    fun zoneOf(name: String?): ZoneId? =
        name?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() }
}

/** AlAdhan calculation methods, Arabic names (prayerCalendar.js:85 PRAYER_METHODS_AR). */
val METHOD_LABELS: Map<Int, String> get() = mapOf(
    0 to WorshipChrome.tr("الشيعة الإثنا عشرية"), 1 to WorshipChrome.tr("جامعة كراتشي"), 2 to WorshipChrome.tr("الجمعية الإسلامية لأمريكا الشمالية (ISNA)"),
    3 to WorshipChrome.tr("رابطة العالم الإسلامي"), 4 to WorshipChrome.tr("أم القرى بمكة المكرمة"), 5 to WorshipChrome.tr("الهيئة المصرية العامة للمساحة"),
    7 to WorshipChrome.tr("جامعة طهران"), 8 to WorshipChrome.tr("منطقة الخليج"), 9 to WorshipChrome.tr("الكويت"), 10 to WorshipChrome.tr("قطر"), 11 to WorshipChrome.tr("سنغافورة"), 12 to WorshipChrome.tr("فرنسا"),
    13 to WorshipChrome.tr("تركيا"), 14 to WorshipChrome.tr("روسيا"), 15 to WorshipChrome.tr("لجنة الرؤية الشرعية"), 16 to WorshipChrome.tr("دبي"), 17 to WorshipChrome.tr("ماليزيا"), 18 to WorshipChrome.tr("تونس"),
    19 to WorshipChrome.tr("الجزائر"), 20 to WorshipChrome.tr("إندونيسيا"), 21 to WorshipChrome.tr("المغرب"), 22 to WorshipChrome.tr("البرتغال (لشبونة)"),
    23 to WorshipChrome.tr("الأردن (وزارة الأوقاف)")
)

/** prayerCalendar.js:93 - the label comes from the method id, never from the name the API sends. */
fun methodLabel(id: Int?): String = id?.let { METHOD_LABELS[it] } ?: ""

/** One day of the cached prayer calendar (the legacy snapshot/calendar row). */
data class PrayerDay(
    val dateKey: String,
    val timezone: String? = null,
    val timings: Map<String, String> = emptyMap(),
    val hijri: String = "",
    val date: String = "",
    val methodId: Int? = null,
    val methodName: String = "",
    /** What the times were computed for, as legacy labels it: the city name in manual mode, the resolved
     *  device city in GPS mode, or «حسب موقع الجهاز» when that lookup returns nothing. */
    val gov: String = "",
    /** High-latitude rule that wrote Fajr/Isha (HighLatitude.kt), empty on an ordinary day. */
    val highLatitude: String = "",
    /** Non-empty when the day's times cannot be stood behind: shown as a warning, never scheduled. */
    val timeWarning: String = ""
)
