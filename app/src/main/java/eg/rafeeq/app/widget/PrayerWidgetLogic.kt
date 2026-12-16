package eg.rafeeq.app.widget

import eg.rafeeq.app.core.ArabicDigits
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

const val KEY_FAJR = "fajr"
const val KEY_SUNRISE = "sunrise"
const val KEY_DHUHR = "dhuhr"
const val KEY_ASR = "asr"
const val KEY_MAGHRIB = "maghrib"
const val KEY_ISHA = "isha"

/** The five prayers the widget draws, in order. Sunrise is not a prayer and is never a row. */
val FARD_KEYS = listOf(KEY_FAJR, KEY_DHUHR, KEY_ASR, KEY_MAGHRIB, KEY_ISHA)

val PRAYER_LABELS = mapOf(
    KEY_FAJR to "الفجر",
    KEY_DHUHR to "الظهر",
    KEY_ASR to "العصر",
    KEY_MAGHRIB to "المغرب",
    KEY_ISHA to "العشاء"
)

/** One stored day, exactly as the app wrote it. Empty strings are days or prayers with no time. */
data class WidgetDay(
    val dateKey: String,
    val hijri: String = "",
    val fajr: String = "",
    val sunrise: String = "",
    val dhuhr: String = "",
    val asr: String = "",
    val maghrib: String = "",
    val isha: String = ""
) {
    fun time(key: String): String = when (key) {
        KEY_FAJR -> fajr
        KEY_SUNRISE -> sunrise
        KEY_DHUHR -> dhuhr
        KEY_ASR -> asr
        KEY_MAGHRIB -> maghrib
        KEY_ISHA -> isha
        else -> ""
    }
}

/**
 * Everything the widget is allowed to know. Empty fields mean the app does not know, and the widget
 * then says so; it never fills a place, a zone or a time in by itself.
 */
data class WidgetSnapshot(
    val place: String = "",
    val method: String = "",
    val timezone: String = "",
    val dhikr: List<String> = emptyList(),
    val days: List<WidgetDay> = emptyList()
)

/**
 * One line of the six the 4x3 widget draws. [isEvent] marks the one that is not a prayer — Shuruq:
 * it belongs in the list because people plan their morning by it, but it is never «the next prayer»
 * and never takes the gold next-prayer mark (Ahmed 2026-12-16).
 */
data class WidgetRow(
    val key: String,
    val label: String,
    val time: String,
    val isNext: Boolean,
    val isPast: Boolean = false,
    val isEvent: Boolean = false
)

sealed class WidgetState {
    /** No place stored: the widget names no city and shows no time. */
    object NoPlace : WidgetState()
    /** A place but no usable day or zone: the widget asks for a refresh instead of guessing. */
    data class NoTimes(val place: String) : WidgetState()
    data class Ready(
        val place: String,
        val method: String,
        val hijri: String,
        val polar: Boolean,
        val rows: List<WidgetRow>,
        val nextLabel: String,
        val nextTime: String,
        val nextAtMillis: Long,
        val dhikr: String,
        /** When the prayer before the next one happened: the progress bar's floor. 0 when unknown. */
        val previousAtMillis: Long = 0L,
        /** The place's own date, written out, for the widget's bottom line. */
        val gregorian: String = "",
        /** The next prayer falls on tomorrow's page (after Isha), so the row says «بكرة». */
        val nextIsTomorrow: Boolean = false,
        /** The six times in order, Shuruq included, for the 4x3 layout. */
        val allRows: List<WidgetRow> = emptyList(),
        /** Friday: the Dhuhr row is named «الجمعة». */
        val friday: Boolean = false
    ) : WidgetState()
}

/**
 * The widget's whole brain, with no Android types in it, so the build machine can prove it with unit
 * tests instead of anyone asserting it by reading.
 */
object PrayerWidgetLogic {

    /** Minutes after local midnight, or -1 when the value is not a time. */
    fun minutes(value: String): Int {
        val parts = value.trim().split(":")
        if (parts.size < 2) return -1
        val hour = parts[0].toIntOrNull() ?: return -1
        val minute = parts[1].toIntOrNull() ?: return -1
        if (hour !in 0..23 || minute !in 0..59) return -1
        return hour * 60 + minute
    }

    fun hasTime(value: String): Boolean = minutes(value) >= 0

    /**
     * Polar day or polar night: the sun never crosses the horizon, so the provider clamps sunset to
     * sunrise and the day's rows stop being events.
     */
    fun isPolar(day: WidgetDay): Boolean {
        val sunrise = minutes(day.sunrise)
        val maghrib = minutes(day.maghrib)
        return sunrise >= 0 && maghrib >= 0 && sunrise == maghrib
    }

    /**
     * Which prayers the clamp moved onto the sunrise instant. Dhuhr is solar noon and needs no horizon
     * crossing, so it keeps its own time even when the clamp lands on the same minute.
     */
    fun clampedKeys(day: WidgetDay): Set<String> {
        if (!isPolar(day)) return emptySet()
        val sunrise = minutes(day.sunrise)
        val out = LinkedHashSet<String>()
        for (key in listOf(KEY_FAJR, KEY_MAGHRIB, KEY_ISHA)) {
            if (minutes(day.time(key)) == sunrise) out.add(key)
        }
        return out
    }

    /** "17:04" becomes "05:04 م"; a missing time becomes "", never a placeholder. */
    fun formatTime(value: String): String {
        val total = minutes(value)
        if (total < 0) return ""
        val hour = total / 60
        val minute = total % 60
        val clock = String.format(Locale.US, "%d:%02d", if (hour % 12 == 0) 12 else hour % 12, minute)
        val padded = if (clock.length < 5) "0$clock" else clock
        return ArabicDigits.of(padded) + " " + if (hour < 12) "ص" else "م"
    }

    /**
     * The clock and its meridiem, apart, so the letter can be drawn differently from the digits. The
     * meridiem is the whole difference between five in the morning and five in the evening.
     */
    fun timeParts(value: String): Pair<String, String> {
        val cut = value.lastIndexOf(' ')
        if (cut <= 0) return value to ""
        return value.substring(0, cut) to value.substring(cut + 1)
    }

    fun parseDateKey(dateKey: String): Triple<Int, Int, Int>? {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31) return null
        return Triple(year, month, day)
    }

    /**
     * The instant a prayer happens in the place's own zone. Sunset and Isha pass midnight in the far
     * north in summer, so a time earlier than sunrise there belongs to the next calendar day.
     */
    fun instantOf(day: WidgetDay, key: String, zone: TimeZone): Long? {
        val total = minutes(day.time(key))
        if (total < 0) return null
        val parsed = parseDateKey(day.dateKey) ?: return null
        val calendar = Calendar.getInstance(zone, Locale.US)
        calendar.clear()
        calendar.set(parsed.first, parsed.second - 1, parsed.third, total / 60, total % 60, 0)
        var millis = calendar.timeInMillis
        val sunrise = minutes(day.sunrise)
        if ((key == KEY_MAGHRIB || key == KEY_ISHA) && sunrise >= 0 && total < sunrise) {
            millis += 24L * 60L * 60L * 1000L
        }
        return millis
    }

    fun dateKeyOf(millis: Long, zone: TimeZone): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        format.timeZone = zone
        return format.format(Date(millis))
    }

    fun nextDateKey(dateKey: String): String? {
        val parsed = parseDateKey(dateKey) ?: return null
        val utc = TimeZone.getTimeZone("UTC")
        val calendar = Calendar.getInstance(utc, Locale.US)
        calendar.clear()
        calendar.set(parsed.first, parsed.second - 1, parsed.third, 12, 0, 0)
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        format.timeZone = utc
        return format.format(calendar.time)
    }

    /** Days since 1970-01-01 for a date, so the dhikr rotation follows the place's date, not UTC's. */
    fun epochDay(dateKey: String): Int {
        val parsed = parseDateKey(dateKey) ?: return Int.MIN_VALUE
        val year = parsed.first
        val month = parsed.second
        val day = parsed.third
        val adjustedYear = if (month <= 2) year - 1 else year
        val era = (if (adjustedYear >= 0) adjustedYear else adjustedYear - 399) / 400
        val yearOfEra = adjustedYear - era * 400
        val dayOfYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + day - 1
        val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
        return era * 146097 + dayOfEra - 719468
    }

    fun dhikrIndex(dateKey: String, size: Int): Int {
        if (size <= 0) return -1
        val day = epochDay(dateKey)
        if (day == Int.MIN_VALUE) return -1
        return Math.floorMod(day, size)
    }

    fun countdownLabel(millisRemaining: Long): String {
        if (millisRemaining <= 0L) return ""
        val totalMinutes = ((millisRemaining + 59_999L) / 60_000L).toInt()
        if (totalMinutes <= 0) return ""
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val hoursPart = if (hours > 0) "${hours}س " else ""
        return ArabicDigits.of("بعد $hoursPart${minutes}د")
    }

    /** «الأحد 16 ديسمبر 2026» in the place's own zone, Western digits. */
    fun gregorianDate(nowMillis: Long, zone: TimeZone): String {
        val format = SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar", "EG"))
        format.timeZone = zone
        return ArabicDigits.of(format.format(Date(nowMillis)))
    }

    /** 0..1: how much of the gap between the last prayer and the next one has passed. */
    fun progressFraction(previousAtMillis: Long, nextAtMillis: Long, nowMillis: Long): Float {
        if (previousAtMillis <= 0L || nextAtMillis <= previousAtMillis) return 0f
        val span = (nextAtMillis - previousAtMillis).toDouble()
        val done = (nowMillis - previousAtMillis).toDouble()
        return (done / span).coerceIn(0.0, 1.0).toFloat()
    }

    /** The six rows of the 4x3 layout: the five prayers plus Shuruq, in the order they happen. */
    fun sixRows(day: WidgetDay, nextKey: String, nextIsToday: Boolean, nowMillis: Long, zone: TimeZone): List<WidgetRow> {
        val clamped = clampedKeys(day)
        val order = listOf(
            KEY_FAJR to (PRAYER_LABELS[KEY_FAJR] ?: ""),
            KEY_SUNRISE to "الشروق",
            KEY_DHUHR to if (isFridayLabel(day.dateKey, zone)) "الجمعة" else (PRAYER_LABELS[KEY_DHUHR] ?: ""),
            KEY_ASR to (PRAYER_LABELS[KEY_ASR] ?: ""),
            KEY_MAGHRIB to (PRAYER_LABELS[KEY_MAGHRIB] ?: ""),
            KEY_ISHA to (PRAYER_LABELS[KEY_ISHA] ?: "")
        )
        val out = ArrayList<WidgetRow>(6)
        for ((key, label) in order) {
            if (key != KEY_SUNRISE && clamped.contains(key)) continue
            if (!hasTime(day.time(key))) continue
            val at = instantOf(day, key, zone)
            out.add(
                WidgetRow(
                    key = key,
                    label = label,
                    time = formatTime(day.time(key)),
                    isNext = nextIsToday && key == nextKey,
                    isPast = at != null && at <= nowMillis,
                    isEvent = key == KEY_SUNRISE
                )
            )
        }
        return out
    }

    /** Friday in the place's own zone: the Dhuhr row is called «الجمعة». */
    fun isFridayLabel(dateKey: String, zone: TimeZone): Boolean {
        val parsed = parseDateKey(dateKey) ?: return false
        val calendar = Calendar.getInstance(zone, Locale.US)
        calendar.clear()
        calendar.set(parsed.first, parsed.second - 1, parsed.third, 12, 0, 0)
        return calendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
    }

    fun state(snapshot: WidgetSnapshot, nowMillis: Long): WidgetState {
        // Muse, 16 Dec: 62 stored days with a blank place said «افتح رفيق عشان نعرف مكانك»
        // on the home screen while the app showed Cairo. Days the app computed are shown;
        // a blank place on the Cairo zone is the app's own default, never a reason to hide times.
        val zoneId = snapshot.timezone.trim()
        val place = snapshot.place.trim().ifEmpty { if (zoneId == "Africa/Cairo") "القاهرة" else "" }
        if (place.isEmpty()) return WidgetState.NoPlace
        if (zoneId.isEmpty()) return WidgetState.NoTimes(place)
        val zone = TimeZone.getTimeZone(zoneId)
        // getTimeZone answers GMT for an id it does not know; the widget must not show a zone the app
        // never computed with.
        if (zone.id != zoneId && zoneId != "GMT") return WidgetState.NoTimes(place)
        val todayKey = dateKeyOf(nowMillis, zone)
        val today = snapshot.days.firstOrNull { it.dateKey == todayKey } ?: return WidgetState.NoTimes(place)
        val tomorrowKey = nextDateKey(todayKey)
        val tomorrow = if (tomorrowKey == null) null else snapshot.days.firstOrNull { it.dateKey == tomorrowKey }

        var bestKey = ""
        var bestAt = Long.MAX_VALUE
        var bestDay: WidgetDay? = null
        for (day in listOfNotNull(today, tomorrow)) {
            val clamped = clampedKeys(day)
            for (key in FARD_KEYS) {
                if (clamped.contains(key)) continue
                val at = instantOf(day, key, zone) ?: continue
                if (at > nowMillis && at < bestAt) {
                    bestAt = at
                    bestKey = key
                    bestDay = day
                }
            }
        }
        if (bestKey.isEmpty() || bestDay == null) return WidgetState.NoTimes(place)

        val clampedToday = clampedKeys(today)
        val rows = FARD_KEYS
            .filter { hasTime(today.time(it)) && !clampedToday.contains(it) }
            .map { key ->
                WidgetRow(
                    key = key,
                    label = if (key == KEY_DHUHR && isFridayLabel(todayKey, zone)) "الجمعة" else (PRAYER_LABELS[key] ?: ""),
                    time = formatTime(today.time(key)),
                    isNext = bestDay == today && key == bestKey
                )
            }
        var previousAt = 0L
        for (day in listOfNotNull(today, tomorrow)) {
            val clampedForPrevious = clampedKeys(day)
            for (key in FARD_KEYS) {
                if (clampedForPrevious.contains(key)) continue
                val at = instantOf(day, key, zone) ?: continue
                if (at <= nowMillis && at > previousAt) previousAt = at
            }
        }
        val six = sixRows(today, bestKey, bestDay == today, nowMillis, zone)
        val isFriday = isFridayLabel(todayKey, zone)
        val dhikr = if (snapshot.dhikr.isEmpty()) "" else {
            val index = dhikrIndex(todayKey, snapshot.dhikr.size)
            if (index < 0) "" else snapshot.dhikr[index]
        }
        return WidgetState.Ready(
            place = place,
            method = snapshot.method.trim(),
            hijri = today.hijri.trim(),
            polar = isPolar(today),
            rows = rows,
            nextLabel = PRAYER_LABELS[bestKey] ?: "",
            nextTime = formatTime(bestDay.time(bestKey)),
            nextAtMillis = bestAt,
            dhikr = dhikr,
            previousAtMillis = previousAt,
            gregorian = gregorianDate(nowMillis, zone),
            nextIsTomorrow = bestDay != today,
            allRows = six,
            friday = isFriday
        )
    }
}
