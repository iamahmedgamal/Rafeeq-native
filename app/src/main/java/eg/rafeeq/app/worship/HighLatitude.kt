package eg.rafeeq.app.worship

import eg.rafeeq.app.storage.KeyValueStore
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Port of src/utils/highLatitude.js. Above roughly 48° in midsummer the sun never drops 18°
 * below the horizon, so Fajr and Isha have no astronomical answer and the provider returns a
 * placeholder (Tromsø 21 June: 00:46 for Fajr, sunrise and Isha alike). The person picks one of
 * four published ways to divide the night; a day the chosen rule cannot put in order carries a
 * warning and is never printed as a time, scheduled, or called to. The stored value and key are
 * the web app's own, so a carried-over store resumes on the same pick.
 */
enum class HighLatitudeRule(
    val id: String,
    private val labelKey: String,
    private val noteKey: String,
    private val sourceKey: String,
) {
    SEVENTH("seventh", "الأُسبع",
        "الليل يتقسم سبع أجزاء: الفجر قبل الشروق بجزء، والعشاء بعد المغرب بجزء.",
        "رابطة العالم الإسلامي (طريقة MWL)"),
    MIDDLE("middle", "منتصف الليل",
        "الفجر والعشاء عند منتصف الليل بين المغرب والشروق. لما الليل قصير جدًا بيرجعوا نفس اللحظة، وساعتها التطبيق بينبّه بدل ما يطبع وقت.",
        "الجمعية الإسلامية لأمريكا الشمالية (ISNA)"),
    ANGLE("angle", "زاوية مخفَّضة",
        "نفس زاوية الفجر والعشاء لكن بتتخفّض درجة درجة لحد ما الشمس توصلها فعلًا في اليوم ده.",
        "ممارسة شائعة في الحساب الفلكي"),
    NEAREST("nearest", "أقرب خط عرض",
        "لو الشمس مش بتغيب خالص، اليوم كله بيتحسب على أقرب خط عرض بتغيب فيه الشمس في نفس اليوم وبنفس خط الطول، والليل بيتقسم سبع أجزاء.",
        "طريقة أقرب خط عرض في الحساب الفلكي");

    // Translated on every read, never frozen at enum construction.
    val label: String get() = WorshipChrome.tr(labelKey)
    val note: String get() = WorshipChrome.tr(noteKey)
    val source: String get() = WorshipChrome.tr(sourceKey)

    companion object {
        const val KEY = "rafeeq_high_latitude_rule"
        fun of(id: String?): HighLatitudeRule = entries.firstOrNull { it.id == id } ?: SEVENTH
        fun read(store: KeyValueStore): HighLatitudeRule = of(store.get(KEY))
        fun save(store: KeyValueStore, rule: HighLatitudeRule) = store.set(KEY, rule.id)
    }
}

object HighLatitude {
    private val ORDER = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")

    private fun minutesOf(value: String?): Int? {
        // Anchored to a real clock value (24:xx is a next-day sunset): an
        // unanchored prefix read "5:123" as 5:12 and "99:99" as a time.
        val m = Regex("^(\\d{1,2}):([0-5]\\d)(?:\\s.*)?$").find((value ?: "").trim()) ?: return null
        val hour = m.groupValues[1].toInt()
        if (hour > 29) return null
        return hour * 60 + m.groupValues[2].toInt()
    }

    /**
     * A day is usable only when every prayer time is present, strictly after the one before,
     * on its own minute. Sunrise is not a prayer: a missing Sunrise alone never makes the
     * day unusable, so it cannot silence the day's adhan (Ahmed 2026-12-17).
     */
    fun orderProblems(timings: Map<String, String>): List<String> {
        val problems = mutableListOf<String>()
        val seen = mutableListOf<Triple<String, Int, Int>>() // key, minutes, clock
        for (key in ORDER) {
            val minutes = minutesOf(timings[key])
            if (minutes == null) { if (key != "Sunrise") problems += "$key missing"; continue }
            if (seen.isNotEmpty() && minutes <= seen.last().second) {
                problems += "$key ${timings[key]} not after ${seen.last().first}"
            }
            val clock = ((minutes % 1440) + 1440) % 1440
            if (seen.any { it.third == clock }) problems += "$key and another both at ${timings[key]}"
            seen += Triple(key, minutes, clock)
        }
        return problems
    }

    fun dayUsable(day: PrayerDay): Boolean =
        day.timeWarning.isBlank() && orderProblems(day.timings).isEmpty()

    private fun nextDateKey(dateKey: String): String =
        runCatching { LocalDate.parse(dateKey).plusDays(1).toString() }.getOrDefault("")

    data class NightSpan(val sunset: Double, val sunriseNext: Double, val night: Double)

    fun nightSpan(dateKey: String, latitude: Double, longitude: Double, timezone: String?): NightSpan? {
        val today = PrayerSolar.solarDay(dateKey, latitude, longitude, timezone) ?: return null
        val tomorrow = PrayerSolar.solarDay(nextDateKey(dateKey), latitude, longitude, timezone) ?: return null
        val sunset = today.sunset ?: return null
        val sunriseNext = tomorrow.sunrise ?: return null
        val night = 1440 - sunset + sunriseNext
        if (!night.isFinite() || night <= 0 || night >= 1440) return null
        return NightSpan(sunset, sunriseNext, night)
    }

    private fun ruleTimes(rule: HighLatitudeRule, span: NightSpan, sun: PrayerSolar.SunDay): Pair<Double, Double>? {
        val (sunset, sunriseNext, night) = span
        return when (rule) {
            HighLatitudeRule.SEVENTH -> (sunriseNext - night / 7) to (sunset + night / 7)
            HighLatitudeRule.MIDDLE -> (sunriseNext - night / 2) to (sunset + night / 2)
            HighLatitudeRule.ANGLE -> {
                for (angle in 18 downTo 12) {
                    val fajr = sun.timeAtAngle(-angle.toDouble(), false)
                    val isha = sun.timeAtAngle(-angle.toDouble(), true)
                    if (fajr != null && isha != null && fajr < isha) return fajr to isha
                }
                null
            }
            HighLatitudeRule.NEAREST -> null
        }
    }

    private data class Nearest(val fajr: Double, val sunrise: Double, val asr: Double?, val maghrib: Double, val isha: Double, val latitude: Double)

    private fun nearestTimes(dateKey: String, latitude: Double, longitude: Double, timezone: String?, asrFactor: Int): Nearest? {
        val towardEquator = if (latitude >= 0) -1 else 1
        var found: Pair<PrayerSolar.SunDay, Double>? = null
        for (step in 1..60) {
            val candidate = latitude + towardEquator * step
            val sun = PrayerSolar.solarDay(dateKey, candidate, longitude, timezone) ?: continue
            val sunrise = sun.sunrise ?: continue
            val sunset = sun.sunset ?: continue
            if (!(sunset > sunrise) || sunset >= 1440) continue
            found = sun to candidate
            break
        }
        val (sun, usedLat) = found ?: return null
        val next = PrayerSolar.solarDay(nextDateKey(dateKey), usedLat, longitude, timezone) ?: return null
        val nextSunrise = next.sunrise ?: return null
        val night = 1440 - sun.sunset!! + nextSunrise
        if (!(night > 0 && night < 1440)) return null
        val share = night / 7
        return Nearest(
            fajr = nextSunrise - share, sunrise = sun.sunrise!!,
            asr = sun.timeAtAsr(asrFactor), maghrib = sun.sunset!!,
            isha = sun.sunset!! + share, latitude = usedLat,
        )
    }

    /** Sunset after midnight is written 24:03 so every reader knows which day it belongs to. */
    fun normalizeDayTimes(timings: Map<String, String>): Map<String, String> {
        val next = LinkedHashMap(timings)
        var previous = Int.MIN_VALUE
        for (key in ORDER) {
            val minutes = minutesOf(next[key]) ?: continue
            if (minutes < previous && (key == "Maghrib" || key == "Isha")) {
                val wrapped = minutes + 1440
                if (wrapped > previous) {
                    val suffix = Regex("^\\d{1,2}:\\d{2}(.*)$").find(next[key] ?: "")?.groupValues?.get(1) ?: ""
                    next[key] = "%02d:%02d%s".format(wrapped / 60, wrapped % 60, suffix)
                    previous = wrapped
                    continue
                }
            }
            previous = minutes
        }
        return next
    }

    data class Result(val timings: Map<String, String>, val applied: String, val warning: String)

    fun apply(
        timings: Map<String, String>, dateKey: String,
        latitude: Double, longitude: Double, timezone: String?,
        rule: HighLatitudeRule = HighLatitudeRule.SEVENTH, asrFactor: Int = 1,
    ): Result {
        val normalized = normalizeDayTimes(timings)
        if (orderProblems(normalized).isEmpty()) return Result(normalized, "", "")
        fun suffix(key: String) =
            Regex("^\\d{1,2}:\\d{2}(.*)$").find(timings[key] ?: "")?.groupValues?.get(1) ?: ""
        fun keepDay(minutes: Double, up: Boolean): String {
            val total = if (up) ceil(minutes - 1e-9).toInt() else floor(minutes).toInt()
            // A rule time before midnight is written on the same clock as a
            // next-day time (24:xx / 23:xx), never as "00:-30".
            val clock = Math.floorMod(total, 1440)
            val hour = if (total < 0) clock / 60 else total / 60
            return "%02d:%02d".format(hour, clock % 60)
        }
        fun finish(next: Map<String, String>, applied: String): Result {
            if (orderProblems(next).isNotEmpty()) {
                return Result(next, applied, if (applied == "middle")
                    WorshipChrome.tr("في اليوم ده الفجر والعشاء بيقعوا في نفس اللحظة بقاعدة منتصف الليل، فمفيش وقت مؤكد يتعرض أو يتنبّه عليه.")
                else WorshipChrome.tr("قاعدة خطوط العرض العالية ما وصلتش لترتيب صحيح للصلوات في اليوم ده، فالمواقيت مش مؤكدة."))
            }
            return Result(next, applied, "")
        }
        if (rule == HighLatitudeRule.NEAREST) {
            val full = nearestTimes(dateKey, latitude, longitude, timezone, asrFactor)
                ?: return Result(normalized, "", WorshipChrome.tr("قاعدة «أقرب خط عرض» ما لقتش خط عرض بتغيب فيه الشمس في اليوم ده، فالمواقيت مش مؤكدة."))
            val next = LinkedHashMap(normalized)
            next["Fajr"] = keepDay(full.fajr, true) + suffix("Fajr")
            next["Sunrise"] = keepDay(full.sunrise, true) + suffix("Sunrise")
            if (full.asr != null) next["Asr"] = keepDay(full.asr, true) + suffix("Asr")
            next["Maghrib"] = keepDay(full.maghrib, true) + suffix("Maghrib")
            next["Isha"] = keepDay(full.isha, false) + suffix("Isha")
            return finish(next, rule.id)
        }
        val span = nightSpan(dateKey, latitude, longitude, timezone)
        val sun = PrayerSolar.solarDay(dateKey, latitude, longitude, timezone)
        if (span == null || sun == null) {
            return Result(normalized, "", WorshipChrome.tr("تعذّر حساب قاعدة خطوط العرض العالية لهذا اليوم، فالمواقيت المعروضة مش مؤكدة."))
        }
        val produced = ruleTimes(rule, span, sun)
            ?: return Result(normalized, "", WorshipChrome.tr("قاعدة خطوط العرض العالية المختارة مش قادرة تحدد الفجر والعشاء في اليوم ده."))
        val next = LinkedHashMap(normalized)
        next["Fajr"] = keepDay(produced.first, true) + suffix("Fajr")
        next["Isha"] = keepDay(produced.second, false) + suffix("Isha")
        return finish(next, rule.id)
    }

    /** Every day in one pass; without a place there is no night to divide and days pass untouched. */
    fun applyToDays(
        days: List<PrayerDay>, latitude: Double?, longitude: Double?,
        rule: HighLatitudeRule, asrFactor: Int = 1,
    ): List<PrayerDay> {
        if (latitude == null || longitude == null || !latitude.isFinite() || !longitude.isFinite()) return days
        return days.map { day ->
            if (day.timings.isEmpty()) return@map day
            val result = apply(day.timings, day.dateKey, latitude, longitude, day.timezone, rule, asrFactor)
            if (result.applied.isEmpty() && result.warning.isEmpty()) {
                if (result.timings == day.timings) day else day.copy(timings = result.timings)
            } else {
                day.copy(timings = result.timings, highLatitude = result.applied, timeWarning = result.warning)
            }
        }
    }
}
