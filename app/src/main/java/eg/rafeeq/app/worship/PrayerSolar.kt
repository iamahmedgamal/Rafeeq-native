package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/**
 * Port of src/utils/prayerSolar.js: the sun for one place and one day, in local clock minutes.
 * Exists for the high-latitude rules (HighLatitude.kt), which divide a night the provider
 * cannot answer for; ordinary days still come from the provider untouched.
 */
object PrayerSolar {
    private const val RAD = PI / 180
    private fun toDeg(rad: Double) = rad / RAD

    class SunDay(
        val transit: Double,
        val sunset: Double?,
        val sunrise: Double?,
        private val at: (Double, Boolean) -> Double?,
        private val phi: Double,
        private val dec: Double,
    ) {
        fun timeAtAngle(altitude: Double, after: Boolean): Double? = at(altitude, after)
        fun timeAtAsr(shadow: Int): Double? {
            val altitude = toDeg(atan(1 / ((if (shadow == 2) 2 else 1) + tan(kotlin.math.abs(phi - dec)))))
            return at(altitude, true)
        }
    }

    private fun julianDay(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5 + 0.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val t = (jd - 2451545.0) / 36525
        val l0 = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)
        val c = sin(m * RAD) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
            sin(2 * m * RAD) * (0.019993 - 0.000101 * t) +
            sin(3 * m * RAD) * 0.000289
        val trueLongitude = l0 + c
        val omega = 125.04 - 1934.136 * t
        val apparentLongitude = trueLongitude - 0.00569 - 0.00478 * sin(omega * RAD)
        val meanObliquity = 23 + (26 + (21.448 - t * (46.815 + t * (0.00059 - t * 0.001813))) / 60) / 60
        val obliquity = meanObliquity + 0.00256 * cos(omega * RAD)
        val declination = toDeg(asin(sin(obliquity * RAD) * sin(apparentLongitude * RAD)))
        val y = tan(obliquity * RAD / 2).let { it * it }
        val equationOfTime = 4 * toDeg(
            y * sin(2 * l0 * RAD) - 2 * e * sin(m * RAD) +
                4 * e * y * sin(m * RAD) * cos(2 * l0 * RAD) -
                0.5 * y * y * sin(4 * l0 * RAD) - 1.25 * e * e * sin(2 * m * RAD)
        )
        return declination to equationOfTime
    }

    /** How far the clock in [timezone] runs ahead of UTC on that day, in minutes. */
    private fun zoneOffsetMinutes(dateKey: String, timezone: String?): Int? {
        if (timezone.isNullOrBlank()) return null
        val date = runCatching { LocalDate.parse(dateKey) }.getOrNull() ?: return null
        val zone = runCatching { ZoneId.of(timezone) }.getOrNull() ?: return null
        val noonUtc = Instant.parse("${date}T12:00:00Z")
        return zone.rules.getOffset(noonUtc).totalSeconds / 60
    }

    fun solarDay(dateKey: String, latitude: Double, longitude: Double, timezone: String?): SunDay? {
        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(dateKey)) return null
        if (!latitude.isFinite() || !longitude.isFinite()) return null
        val offset = zoneOffsetMinutes(dateKey, timezone) ?: return null
        val parts = dateKey.split("-").map { it.toInt() }
        val (declination, equationOfTime) = sunPosition(julianDay(parts[0], parts[1], parts[2]))
        val transit = 720 - 4 * longitude - equationOfTime + offset
        val phi = latitude * RAD
        val dec = declination * RAD
        fun hourAngle(altitude: Double): Double? {
            val cosine = (sin(altitude * RAD) - sin(phi) * sin(dec)) / (cos(phi) * cos(dec))
            if (!cosine.isFinite() || cosine > 1 || cosine < -1) return null
            return toDeg(acos(cosine))
        }
        val at = { altitude: Double, after: Boolean ->
            hourAngle(altitude)?.let { transit + (if (after) 1 else -1) * it * 4 }
        }
        return SunDay(transit, at(-0.833, true), at(-0.833, false), at, phi, dec)
    }
}
