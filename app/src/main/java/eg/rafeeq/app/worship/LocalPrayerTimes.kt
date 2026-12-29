package eg.rafeeq.app.worship

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer times computed on the phone, for the days the provider does not answer (29 Dec 2026, studio pass: a
 * fresh install with no reply from AlAdhan showed «المواقيت مش متاحة دلوقتي» on the home card and nothing else).
 *
 * The Egyptian General Authority of Survey angles - Fajr at 19.5°, Isha at 17.5° below the horizon - which is
 * method 5, the one every manual Egyptian city already asks the provider for. Asr follows the person's school
 * through its shadow factor. The sun's position is the standard low-precision solar model (the one PrayTimes and
 * the provider's own references use), good to well under a minute in Egypt's latitudes; times are rounded to the
 * minute, so a computed day and a provider day agree to within a minute or two.
 *
 * Used only as a fallback: a provider answer always wins, so nothing changes for a person who is online.
 */
object LocalPrayerTimes {
    const val FAJR_ANGLE = 19.5
    const val ISHA_ANGLE = 17.5
    const val METHOD_ID = 5

    fun month(lat: Double, lng: Double, ym: YearMonth, zone: ZoneId, shadowFactor: Double = 1.0, place: String = ""): List<PrayerDay> =
        (1..ym.lengthOfMonth()).mapNotNull { d -> day(lat, lng, ym.atDay(d), zone, shadowFactor, place) }

    fun day(lat: Double, lng: Double, date: LocalDate, zone: ZoneId, shadowFactor: Double = 1.0, place: String = ""): PrayerDay? {
        if (!lat.isFinite() || !lng.isFinite() || abs(lat) > 65) return null
        val offsetHours = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date) - lng / (15 * 24.0)
        fun sun(t: Double): Pair<Double, Double> { // declination (deg), equation of time (hours)
            val d = jd + t - 2451545.0
            val g = fix(357.529 + 0.98560028 * d, 360.0)
            val q = fix(280.459 + 0.98564736 * d, 360.0)
            val l = fix(q + 1.915 * sinD(g) + 0.020 * sinD(2 * g), 360.0)
            val e = 23.439 - 0.00000036 * d
            val ra = fix(atanD2(cosD(e) * sinD(l), cosD(l)) / 15.0, 24.0)
            return asinD(sinD(e) * sinD(l)) to (q / 15.0 - ra)
        }
        fun noon(t: Double) = fix(12 - sun(t).second, 24.0)
        fun angleTime(angle: Double, t: Double, ccw: Boolean): Double? {
            val decl = sun(t).first
            val c = (-sinD(angle) - sinD(decl) * sinD(lat)) / (cosD(decl) * cosD(lat))
            if (c < -1 || c > 1) return null
            val h = acosD(c) / 15.0
            return noon(t) + if (ccw) -h else h
        }
        fun asrTime(t: Double): Double? {
            val decl = sun(t).first
            val angle = -acotD(shadowFactor + tanD(abs(lat - decl)))
            return angleTime(angle, t, false)
        }
        // First pass on day-fractions, second pass refined on the first pass's own answers.
        val g0 = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0, 18.0).map { it / 24.0 }
        fun pass(p: List<Double>): List<Double?> = listOf(
            angleTime(FAJR_ANGLE, p[0], true),
            angleTime(0.833, p[1], true),
            noon(p[2]),
            asrTime(p[3]),
            angleTime(0.833, p[4], false),
            angleTime(ISHA_ANGLE, p[5], false),
        )
        val first = pass(g0)
        if (first.any { it == null }) return null
        val second = pass(first.map { it!! / 24.0 })
        if (second.any { it == null }) return null
        val local = second.map { it!! + offsetHours - lng / 15.0 }
        val keys = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha")
        val timings = LinkedHashMap<String, String>()
        keys.forEachIndexed { i, k -> timings[k] = clock(local[i]) }
        return PrayerDay(
            dateKey = date.toString(),
            timezone = zone.id,
            timings = timings,
            methodId = METHOD_ID,
            methodName = "Egyptian General Authority of Survey",
            gov = place,
        )
    }

    private fun clock(hours: Double): String {
        val minutes = Math.round(fix(hours, 24.0) * 60).toInt() % (24 * 60)
        return LocalTime.of(minutes / 60, minutes % 60).toString()
    }

    private fun julian(date: LocalDate): Double {
        var y = date.year; var m = date.monthValue; val d = date.dayOfMonth
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }
    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun sinD(d: Double) = sin(rad(d))
    private fun cosD(d: Double) = cos(rad(d))
    private fun tanD(d: Double) = tan(rad(d))
    private fun asinD(x: Double) = deg(asin(x))
    private fun acosD(x: Double) = deg(acos(x))
    private fun atanD2(y: Double, x: Double) = deg(atan2(y, x))
    private fun acotD(x: Double) = deg(atan(1 / x))
}
