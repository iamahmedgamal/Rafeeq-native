package eg.rafeeq.app.widget

import eg.rafeeq.app.core.ArabicDigits
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.worship.HijriEgypt
import eg.rafeeq.app.worship.PrayerCityTables
import eg.rafeeq.app.worship.PrayerSolar
import eg.rafeeq.app.worship.WorshipDateFormat

const val KEY_FAJR = "fajr"
const val KEY_SUNRISE = "sunrise"
const val KEY_DHUHR = "dhuhr"
const val KEY_ASR = "asr"
const val KEY_MAGHRIB = "maghrib"
const val KEY_ISHA = "isha"

/** The five prayers the widget draws, in order. Sunrise is not a prayer and is never a row. */
val FARD_KEYS = listOf(KEY_FAJR, KEY_DHUHR, KEY_ASR, KEY_MAGHRIB, KEY_ISHA)

val PRAYER_LABELS get() = mapOf(
    KEY_FAJR to WorshipChrome.tr("الفجر"),
    KEY_DHUHR to WorshipChrome.tr("الظهر"),
    KEY_ASR to WorshipChrome.tr("العصر"),
    KEY_MAGHRIB to WorshipChrome.tr("المغرب"),
    KEY_ISHA to WorshipChrome.tr("العشاء")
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
 * Everything the widget is allowed to know. Empty fields mean the app does not know: with no
 * known place the widget falls back to Cairo, explicitly labelled «القاهرة · افتراضي» with
 * locally computed Cairo times; a known place is never replaced.
 */
data class WidgetSnapshot(
    val place: String = "",
    val method: String = "",
    val timezone: String = "",
    val dhikr: List<String> = emptyList(),
    val days: List<WidgetDay> = emptyList(),
    /** True only for the Cairo fallback shown when no place is known yet; labelled as such. */
    val isDefaultPlace: Boolean = false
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
        // AlAdhan writes "05:12 (EET)": a stored snapshot in that shape must still
        // draw, so any suffix after the first space is dropped before parsing.
        val parts = value.trim().substringBefore(' ').split(":")
        if (parts.size < 2) return -1
        val hour = parts[0].toIntOrNull() ?: return -1
        val minute = parts[1].toIntOrNull() ?: return -1
        // 24:03..47:59 is the app-wide encoding for a prayer after midnight
        // (HighLatitude.normalizeDayTimes / PrayerCalendar.prayerInstant):
        // rejecting it dropped Maghrib/Isha from the widget in the far north.
        if (hour !in 0..47 || minute !in 0..59) return -1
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

    /** "17:04" becomes "5:04 م" (no leading zero, Ahmed 2026-12-17); a missing time becomes "", never a placeholder. */
    fun formatTime(value: String): String {
        val total = minutes(value)
        if (total < 0) return ""
        val hour = (total / 60) % 24
        val minute = total % 60
        val clock = String.format(Locale.US, "%d:%02d", if (hour % 12 == 0) 12 else hour % 12, minute)
        return ArabicDigits.of(clock) + " " + if (hour < 12) WorshipChrome.tr("ص") else WorshipChrome.tr("م")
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
        calendar.set(parsed.first, parsed.second - 1, parsed.third, (total / 60) % 24, total % 60, 0)
        var millis = calendar.timeInMillis + (total / 1440) * 24L * 60L * 60L * 1000L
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

    fun nextDateKey(dateKey: String): String? = shiftedDateKey(dateKey, 1)

    fun previousDateKey(dateKey: String): String? = shiftedDateKey(dateKey, -1)

    private fun shiftedDateKey(dateKey: String, days: Int): String? {
        val parsed = parseDateKey(dateKey) ?: return null
        val utc = TimeZone.getTimeZone("UTC")
        val calendar = Calendar.getInstance(utc, Locale.US)
        calendar.clear()
        calendar.set(parsed.first, parsed.second - 1, parsed.third, 12, 0, 0)
        calendar.add(Calendar.DAY_OF_MONTH, days)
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
        val hoursPart = if (hours > 0) WorshipChrome.tr("{h}س ", mapOf("h" to (hours))) else ""
        return ArabicDigits.of(WorshipChrome.tr("بعد {hours}{minutes}د", mapOf("hours" to (hoursPart), "minutes" to (minutes))))
    }

    /** «الأحد 16 ديسمبر 2026» in the place's own zone, Western digits. */
    fun gregorianDate(nowMillis: Long, zone: TimeZone): String {
        // The widget speaks the interface language: an English home shows an English date,
        // not an Arabic one with the chrome around it translated (Muse, 2026-12-17 shot).
        val english = Strings.lang == "en"
        val format = SimpleDateFormat("EEEE d MMMM yyyy", if (english) Locale.US else Locale("ar", "EG"))
        format.timeZone = zone
        val text = format.format(Date(nowMillis))
        return if (english) text else ArabicDigits.of(text)
    }

    /**
     * The stored Hijri date with its month named: AlAdhan writes «08-07-1448», and digits alone
     * on the home screen read as a code, not a date (Ahmed 2026-12-17). «8 رجب 1448» in Arabic,
     * «8 Rajab 1448» in English (the month names translate through WorshipChrome). An ISO-shaped
     * Hijri value is named too; anything already written out passes through untouched.
     */
    fun formatHijri(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        val iso = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").find(value)
        if (iso != null) {
            val month = iso.groupValues[2].toInt()
            val day = iso.groupValues[3].toInt()
            if (month in 1..12 && day in 1..30) {
                return WorshipDateFormat.hijriApiToWords(
                    String.format(Locale.US, "%02d-%02d-%s", day, month, iso.groupValues[1])
                )
            }
            return value
        }
        return WorshipDateFormat.hijriApiToWords(value)
    }

    /**
     * How far the fill has to be pulled back from the END of the track, in pixels (main, 29 Dec 2026).
     *
     * The bar was a 2dp line whose visible width was the share REMAINING, with a sun riding its edge, so on a
     * phone's card it read as a horizon line under the mosque rather than as progress. A progress bar is a track
     * at full width plus a fill that starts at the start edge and stops at [fraction]; the fill's box is padded on
     * the end side by what is left. Full -> 0, empty -> the whole track.
     */
    fun progressTravelPx(fraction: Float, trackPx: Int): Int {
        if (trackPx <= 0) return 0
        val f = fraction.coerceIn(0f, 1f)
        return ((1f - f) * trackPx).toInt().coerceIn(0, trackPx)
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
            KEY_SUNRISE to WorshipChrome.tr("الشروق"),
            KEY_DHUHR to if (isFridayLabel(day.dateKey, zone)) WorshipChrome.tr("الجمعة") else (PRAYER_LABELS[KEY_DHUHR] ?: ""),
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

    /** A zone id the app can stand behind, or "" - getTimeZone answers GMT for an id it does not know. */
    fun validZoneId(raw: String): String {
        val zoneId = raw.trim()
        if (zoneId.isEmpty()) return ""
        return if (TimeZone.getTimeZone(zoneId).id == zoneId || zoneId == "GMT") zoneId else ""
    }

    /**
     * The place a zone names, for a snapshot whose writer left the place blank. Any real zone
     * counts, not Africa/Cairo by name: a device in Riyadh or Los Angeles holding computed days
     * must show them, labelled by the zone those days were computed in.
     */
    fun placeLabelForZone(rawZoneId: String): String = when (val zoneId = validZoneId(rawZoneId)) {
        "" -> ""
        "Africa/Cairo" -> WorshipChrome.tr("القاهرة")
        else -> zoneId.substringAfterLast('/').replace('_', ' ')
    }

    /**
     * True when a place label names Egypt: «مصر · القاهرة», any governorate label or key
     * («الجيزة» / "Giza"), and the English forms the language switch writes ("Egypt · Cairo").
     * Matching is per separator token, never substring: «ليبيا · مصراتة» contains «مصر» and
     * «الصحراء الغربية»/«تيمور الشرقية» contain governorate labels, and a substring check
     * forced those known world cities onto Africa/Cairo.
     */
    /**
     * True when the label names Cairo and nothing else: «القاهرة», «مصر · القاهرة», "Cairo", "Egypt · Cairo".
     *
     * The app writes «مصر · القاهرة» for its own fallback and for a Cairo the person picked, through the same
     * `PrayerPicker.placeLabel`, so a stored snapshot cannot tell the two apart. Main's decision on that
     * ambiguity (28 Dec): read it as the default. Presenting the fallback as the person's own city is the
     * defect being fixed - screens #1362 on 3d52b5d8 show the dark card «القاهرة · افتراضي» and the light one
     * «القاهرة» in the same minute, because the app's writer hands over «مصر · القاهرة», `healed()` let it
     * through as an Egypt place, and the widget strips the «مصر · » prefix before it draws.
     *
     * A governorate label («الجيزة», «الدقهلية») is not Cairo and keeps its own name.
     */
    fun isCairoPlace(rawPlace: String): Boolean {
        val tokens = rawPlace.split("·", "-", ",", "/").map { it.trim() }.filter { it.isNotEmpty() }
            .filterNot { it == "افتراضي" || it.equals("Default", ignoreCase = true) }
        if (tokens.isEmpty()) return false
        fun cairo(token: String) = token == "القاهرة" || token.equals("Cairo", ignoreCase = true)
        if (tokens.none { cairo(it) }) return false
        return tokens.all { cairo(it) || it == "مصر" || it.equals("Egypt", ignoreCase = true) }
    }

    fun isEgyptPlace(rawPlace: String): Boolean {
        val place = rawPlace.trim()
        if (place.isEmpty()) return false
        val tokens = place.split("·", "-", ",", "/").map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.any { it == "مصر" || it.equals("Egypt", ignoreCase = true) }) return true
        return PrayerCityTables.CITIES.any { (key, label) ->
            tokens.any { token ->
                token == label || token == "محافظة $label" || token.equals(key, ignoreCase = true)
            }
        }
    }

    /** The explicit Cairo fallback label: never presented as the user's own city. */
    fun defaultPlaceLabel(): String = WorshipChrome.tr("القاهرة") // Ahmed, 30 Dec: Cairo is the default, the word «افتراضي» is not drawn

    /**
     * A stored snapshot with its place/zone made consistent. Ahmed 2026-12-17: with no GPS
     * and no known place the widget shows Cairo by default, explicitly labelled default,
     * instead of «افتح رفيق عشان نعرف مكانك». A known city anywhere keeps its own place
     * and zone untouched; a blank place over computed days is labelled from those days'
     * own zone. An Egypt place always draws in Africa/Cairo.
     */
    fun healed(
        snapshot: WidgetSnapshot,
        deviceZoneId: String = "",
        daysPresent: Boolean = snapshot.days.isNotEmpty()
    ): WidgetSnapshot {
        val place = snapshot.place.trim()
        return when {
            snapshot.isDefaultPlace ->
                snapshot.copy(place = defaultPlaceLabel(), timezone = "Africa/Cairo")
            // A Cairo label with nothing to set it apart from the fallback. Both forms the app writes land here:
            // the bare «القاهرة» a zone label used to leave in the snapshot, and the «مصر · القاهرة» its own
            // default writer hands over. The zone is not consulted, because the writer stamps Africa/Cairo on a
            // picked Cairo too (screens #1362, 28 Dec: dark «القاهرة · افتراضي», light «القاهرة» in the same
            // minute). Main's decision: when a Cairo cannot be told from the fallback, it is the fallback.
            isCairoPlace(place) -> snapshot.copy(
                place = defaultPlaceLabel(), timezone = "Africa/Cairo", isDefaultPlace = true
            )
            // It sits ABOVE isEgyptPlace on purpose (review, 28 Dec): that branch also matches a bare «القاهرة»
            // through PrayerCityTables.CITIES, so below it this branch would never be reached. And when someone did
            // pick Cairo from a list that stores the bare label, this reads it as the fallback - the rule being
            // protected (never present the fallback as the person's city) matters more than the other direction.
            isEgyptPlace(place) -> snapshot.copy(place = place, timezone = "Africa/Cairo")
            place.isNotEmpty() -> snapshot.copy(place = place)
            validZoneId(deviceZoneId) == "Africa/Cairo" -> snapshot.copy(
                place = defaultPlaceLabel(), timezone = "Africa/Cairo", isDefaultPlace = true
            )
            // A Cairo zone with no stored place is the Cairo fallback, not the person's own city: it takes the
            // labelled default and the flag, exactly like the device-zone branch above. Without this the same
            // unknown place read «القاهرة» on one path and «القاهرة · افتراضي» on the other (28 Dec, screens
            // #1346), which presents the fallback as a place the person chose (Ahmed, 17 Dec).
            validZoneId(snapshot.timezone) == "Africa/Cairo" && daysPresent ->
                snapshot.copy(
                    place = defaultPlaceLabel(), timezone = "Africa/Cairo", isDefaultPlace = true
                )
            validZoneId(snapshot.timezone).isNotEmpty() && daysPresent ->
                snapshot.copy(place = placeLabelForZone(snapshot.timezone))
            else -> snapshot.copy(
                place = defaultPlaceLabel(), timezone = "Africa/Cairo", isDefaultPlace = true
            )
        }
    }

    /**
     * Cairo's own day computed locally (Egyptian method: Fajr 19.5, Isha 17.5, Asr shadow 1)
     * for the default fallback before the app has ever written a snapshot. Real solar
     * calculation for Cairo's coordinates, not a guessed or stale time.
     */
    fun defaultCairoDay(dateKey: String): WidgetDay? {
        val (lat, lng) = PrayerCityTables.COORDS["Cairo"] ?: return null
        val sun = PrayerSolar.solarDay(dateKey, lat, lng, "Africa/Cairo") ?: return null
        fun fmt(minutes: Double?): String {
            if (minutes == null || !minutes.isFinite()) return ""
            val total = Math.round(minutes).toInt()
            if (total !in 0..1439) return ""
            return String.format(Locale.US, "%02d:%02d", total / 60, total % 60)
        }
        // The Hijri date has to be computed here too, not left blank: with no stored day the widget draws
        // today's times from this function, and an empty hijri hid the date line entirely - the card showed
        // times with no date at all. Same Egyptian calendar the home screen reads (HijriEgypt, Dar al-Ifta).
        val hijri = HijriEgypt.dayFor(dateKey)?.let { "${it.year}-${it.month}-${it.day}" } ?: ""
        return WidgetDay(
            dateKey = dateKey,
            hijri = hijri,
            fajr = fmt(sun.timeAtAngle(-19.5, false)),
            sunrise = fmt(sun.sunrise),
            dhuhr = fmt(sun.transit),
            asr = fmt(sun.timeAtAsr(1)),
            maghrib = fmt(sun.sunset),
            isha = fmt(sun.timeAtAngle(-17.5, true))
        )
    }

    fun state(snapshot: WidgetSnapshot, nowMillis: Long, deviceZoneId: String = ""): WidgetState {
        val snapshot = healed(snapshot, deviceZoneId)
        // Muse, 16 Dec: 62 stored days with a blank place said «افتح رفيق عشان نعرف مكانك»
        // on the home screen while the app showed Cairo. Days the app computed are shown;
        // a blank place is labelled from the days' own zone - any zone, not Cairo by name -
        // and is never a reason to hide times the app already holds.
        val zoneId = snapshot.timezone.trim()
        val place = snapshot.place.trim().ifEmpty { placeLabelForZone(zoneId) }
        if (place.isEmpty()) return WidgetState.NoPlace
        if (zoneId.isEmpty()) return WidgetState.NoTimes(place)
        val zone = TimeZone.getTimeZone(zoneId)
        // getTimeZone answers GMT for an id it does not know; the widget must not show a zone the app
        // never computed with.
        if (zone.id != zoneId && zoneId != "GMT") return WidgetState.NoTimes(place)
        val todayKey = dateKeyOf(nowMillis, zone)
        val tomorrowKey = nextDateKey(todayKey)
        // Default Cairo with no usable stored day for today (app never opened, or a stored
        // row whose times are all blank): compute Cairo locally so the widget is alive
        // immediately, still labelled default. A known city never gets computed times.
        fun usable(day: WidgetDay?): WidgetDay? =
            day?.takeIf { stored -> FARD_KEYS.any { hasTime(stored.time(it)) } }
        val today: WidgetDay? = usable(snapshot.days.firstOrNull { it.dateKey == todayKey })
            ?: if (snapshot.isDefaultPlace) defaultCairoDay(todayKey) else null
        if (today == null) return WidgetState.NoTimes(place)
        val tomorrow = usable(
            if (tomorrowKey == null) null else snapshot.days.firstOrNull { it.dateKey == tomorrowKey }
        ) ?: if (snapshot.isDefaultPlace && tomorrowKey != null) defaultCairoDay(tomorrowKey) else null
        // Yesterday only floors the progress bar: without it the bar sat at zero all night
        // between Isha and Fajr, because today/tomorrow hold no prayer before Fajr.
        val yesterdayKey = previousDateKey(todayKey)
        val yesterday = usable(
            if (yesterdayKey == null) null else snapshot.days.firstOrNull { it.dateKey == yesterdayKey }
        ) ?: if (snapshot.isDefaultPlace && yesterdayKey != null) defaultCairoDay(yesterdayKey) else null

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
        val best: WidgetDay = bestDay

        val clampedToday = clampedKeys(today)
        val rows = FARD_KEYS
            .filter { hasTime(today.time(it)) && !clampedToday.contains(it) }
            .map { key ->
                WidgetRow(
                    key = key,
                    label = if (key == KEY_DHUHR && isFridayLabel(todayKey, zone)) WorshipChrome.tr("الجمعة") else (PRAYER_LABELS[key] ?: ""),
                    time = formatTime(today.time(key)),
                    isNext = best == today && key == bestKey
                )
            }
        var previousAt = 0L
        for (day in listOfNotNull(yesterday, today, tomorrow)) {
            val clampedForPrevious = clampedKeys(day)
            for (key in FARD_KEYS) {
                if (clampedForPrevious.contains(key)) continue
                val at = instantOf(day, key, zone) ?: continue
                if (at <= nowMillis && at > previousAt) previousAt = at
            }
        }
        val six = sixRows(today, bestKey, best == today, nowMillis, zone)
        val isFriday = isFridayLabel(todayKey, zone)
        val dhikr = if (snapshot.dhikr.isEmpty()) "" else {
            val index = dhikrIndex(todayKey, snapshot.dhikr.size)
            if (index < 0) "" else snapshot.dhikr[index]
        }
        return WidgetState.Ready(
            place = place,
            method = snapshot.method.trim(),
            hijri = formatHijri(today.hijri),
            polar = isPolar(today),
            rows = rows,
            nextLabel = PRAYER_LABELS[bestKey] ?: "",
            nextTime = formatTime(best.time(bestKey)),
            nextAtMillis = bestAt,
            dhikr = dhikr,
            previousAtMillis = previousAt,
            gregorian = gregorianDate(nowMillis, zone),
            nextIsTomorrow = best != today,
            allRows = six,
            friday = isFriday
        )
    }
}
