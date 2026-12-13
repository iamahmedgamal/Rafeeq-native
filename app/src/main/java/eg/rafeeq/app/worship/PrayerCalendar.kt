package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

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
    val TIMES_LIST = listOf(
        "Fajr" to "الفجر",
        "Sunrise" to "الشروق",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء"
    )

    val PRAYER_LIST = listOf(
        "Fajr" to "الفجر",
        "Dhuhr" to "الظهر",
        "Asr" to "العصر",
        "Maghrib" to "المغرب",
        "Isha" to "العشاء"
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
        if (hour > 23 || minute > 59) return null
        return try {
            LocalDateTime.of(LocalDate.parse(dateKey), LocalTime.of(hour, minute))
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

    fun formatPrayerTime(value: String?, lang: String = "ar"): String {
        val match = Regex("^(\\d{1,2}):(\\d{2})").find(value ?: "") ?: return "—"
        val hour = match.groupValues[1].toInt()
        val minute = match.groupValues[2]
        if (hour > 23 || minute.toInt() > 59) return "—"
        val h12 = hour % 12
        val clock = "${if (h12 == 0) 12 else h12}:$minute"
        if (lang == "en") return "$clock ${if (hour < 12) "AM" else "PM"}"
        return clock.padStart(5, '0') + " " + (if (hour < 12) "ص" else "م")
    }

    val PRAYER_METHODS_AR = mapOf(
        0 to "الشيعة الإثنا عشرية", 1 to "جامعة كراتشي", 2 to "الجمعية الإسلامية لأمريكا الشمالية (ISNA)",
        3 to "رابطة العالم الإسلامي", 4 to "أم القرى بمكة المكرمة", 5 to "الهيئة المصرية العامة للمساحة",
        7 to "جامعة طهران", 8 to "منطقة الخليج", 9 to "الكويت", 10 to "قطر", 11 to "سنغافورة",
        12 to "فرنسا", 13 to "تركيا", 14 to "روسيا", 15 to "لجنة الرؤية الشرعية", 16 to "دبي",
        17 to "ماليزيا", 18 to "تونس", 19 to "الجزائر", 20 to "إندونيسيا"
    )

    fun prayerMethodLabel(methodId: Int?): String =
        methodId?.let { PRAYER_METHODS_AR[it] } ?: ""

    fun zoneOf(name: String?): ZoneId? =
        name?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() }
}

/** AlAdhan calculation methods, Arabic names (prayerCalendar.js:85 PRAYER_METHODS_AR). */
val METHOD_LABELS: Map<Int, String> = mapOf(
    0 to "الشيعة الإثنا عشرية", 1 to "جامعة كراتشي", 2 to "الجمعية الإسلامية لأمريكا الشمالية (ISNA)",
    3 to "رابطة العالم الإسلامي", 4 to "أم القرى بمكة المكرمة", 5 to "الهيئة المصرية العامة للمساحة",
    7 to "جامعة طهران", 8 to "منطقة الخليج", 9 to "الكويت", 10 to "قطر", 11 to "سنغافورة", 12 to "فرنسا",
    13 to "تركيا", 14 to "روسيا", 15 to "لجنة الرؤية الشرعية", 16 to "دبي", 17 to "ماليزيا", 18 to "تونس",
    19 to "الجزائر", 20 to "إندونيسيا"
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
    val gov: String = ""
)
