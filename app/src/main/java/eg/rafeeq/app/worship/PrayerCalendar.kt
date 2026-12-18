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
    val PRAYER_KEYS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")
    /**
     * Worship.jsx:800. The times card lists six rows, sunrise among them; Worship.jsx:801 fardNames is the five
     * that are prayed, and that shorter list is what the "x / 5 فروض" tracker counts. The port had only the five
     * and used them for both, so الشروق disappeared from the times card.
     */
    val TIMES_LIST get() = listOf(
        "Fajr" to WorshipChrome.tr("الفجر"),
        "Sunrise" to WorshipChrome.tr("الشروق"),
        "Dhuhr" to WorshipChrome.tr("الظهر"),
        "Asr" to WorshipChrome.tr("العصر"),
        "Maghrib" to WorshipChrome.tr("المغرب"),
        "Isha" to WorshipChrome.tr("العشاء")
    )

    val PRAYER_LIST get() = listOf(
        "Fajr" to WorshipChrome.tr("الفجر"),
        "Dhuhr" to WorshipChrome.tr("الظهر"),
        "Asr" to WorshipChrome.tr("العصر"),
        "Maghrib" to WorshipChrome.tr("المغرب"),
        "Isha" to WorshipChrome.tr("العشاء")
    )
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

    fun upcomingPrayerDays(days: List<PrayerDay>, now: Instant): List<PrayerDay> =
        days.filter { day ->
            val end = prayerInstant(day.dateKey, "23:59", zoneOf(day.timezone))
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
        // Dhuhr reads «ظهرًا» on every surface (card, widget, worship rows, share):
        // 11:52 is before noon, so «ص» is technically right and reads wrong.
        val meridiem = when {
            key == "Dhuhr" && Strings.lang != "en" -> "ظهرًا"
            hour < 12 -> WorshipChrome.tr("ص")
            else -> WorshipChrome.tr("م")
        }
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
