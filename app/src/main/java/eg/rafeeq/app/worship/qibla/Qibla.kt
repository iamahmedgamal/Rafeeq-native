package eg.rafeeq.app.worship.qibla

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Pure qibla math, separated from drawing so it tests without a device.
 * Bearing is a function of (lat, lng) only.
 */
object Qibla {
    const val KAABA_LAT = 21.4225
    const val KAABA_LNG = 39.8262

    /** Initial great-circle bearing to the Kaaba, degrees clockwise from true north, 0..360. */
    fun bearingDeg(lat: Double, lng: Double): Double {
        val phi1 = Math.toRadians(lat)
        val phi2 = Math.toRadians(KAABA_LAT)
        val dLambda = Math.toRadians(KAABA_LNG - lng)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /**
     * A magnetic heading turned into a true one. The bearing above is measured from true north, while the
     * device's compass reports the direction of magnetic north, and in Egypt the two differ by four to five
     * degrees: comparing them directly pointed the needle that much east of the Kaaba. The declination comes
     * from the device's own geomagnetic model at the person's coordinates and date (QiblaScreen asks for it),
     * so nothing here is estimated and the screen says nothing about an estimate.
     */
    fun trueHeading(magneticHeading: Double, declinationDeg: Double): Double =
        ((magneticHeading + declinationDeg) % 360.0 + 360.0) % 360.0

    /** Needle rotation relative to device heading, -180..180. 0 = facing qibla. */
    fun needleDeg(bearing: Double, heading: Double): Double {
        var d = (bearing - heading) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    /**
     * What the needle shows: relative to the device heading when there is one,
     * and the bearing itself (north up) when there is no sensor — a static
     * needle pinned to 0 pointed north while the text said 135° جنوب شرق.
     */
    fun displayNeedleDeg(bearing: Double, heading: Double?): Double =
        if (heading == null) bearing else needleDeg(bearing, heading)

    /**
     * Canvas angle for a needle direction: 0 = up (north), clockwise positive,
     * so 135 (south-east) maps to +45 in canvas coordinates (x right, y down) —
     * the down-right quadrant. The screen must draw this in an LTR layout
     * direction: under RTL the canvas mirrors horizontally and the needle
     * lands on the wrong side (video, 2026-12-14).
     */
    fun canvasAngleDeg(needleDeg: Double): Double = needleDeg - 90.0

    fun isAligned(bearing: Double, heading: Double, toleranceDeg: Double = 3.0): Boolean =
        kotlin.math.abs(needleDeg(bearing, heading)) <= toleranceDeg

    /**
     * One low-pass step toward a fresh sensor heading, along the shortest arc.
     * Raw rotation-vector headings jitter a few degrees at rest, and a dial fed
     * them directly shakes; a naive average also spins the long way across the
     * 359→0 wrap. [previous] null (first reading) returns [next] unchanged.
     */
    fun smoothHeadingDeg(previous: Double?, next: Double, alpha: Double = 0.18): Double {
        if (previous == null) return ((next % 360.0) + 360.0) % 360.0
        val step = needleDeg(next, previous) * alpha.coerceIn(0.0, 1.0)
        return ((previous + step) % 360.0 + 360.0) % 360.0
    }

    fun directionAr(bearing: Double): String = when {
        bearing < 22.5 || bearing >= 337.5 -> WorshipChrome.tr("شمال")
        bearing < 67.5 -> WorshipChrome.tr("شمال شرق")
        bearing < 112.5 -> WorshipChrome.tr("شرق")
        bearing < 157.5 -> WorshipChrome.tr("جنوب شرق")
        bearing < 202.5 -> WorshipChrome.tr("جنوب")
        bearing < 247.5 -> WorshipChrome.tr("جنوب غرب")
        bearing < 292.5 -> WorshipChrome.tr("غرب")
        else -> WorshipChrome.tr("شمال غرب")
    }
}
