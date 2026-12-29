package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class LocalPrayerTimesTest {
    private val cairo = 30.0444 to 31.2357
    private val zone = ZoneId.of("Africa/Cairo")

    private fun minutes(hhmm: String): Int = hhmm.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    private fun assertNear(expected: String, actual: String?, label: String) {
        assertNotNull(label, actual)
        val diff = kotlin.math.abs(minutes(expected) - minutes(actual!!))
        assertTrue("$label: expected about $expected, got $actual", diff <= 3)
    }

    @Test fun cairoWinterDayMatchesTheSurveyAuthorityCalendar() {
        val day = LocalPrayerTimes.day(cairo.first, cairo.second, LocalDate.of(2026, 12, 29), zone)!!
        assertNear("05:18", day.timings["Fajr"], "Fajr")
        assertNear("06:49", day.timings["Sunrise"], "Sunrise")
        assertNear("11:58", day.timings["Dhuhr"], "Dhuhr")
        assertNear("14:46", day.timings["Asr"], "Asr")
        assertNear("17:06", day.timings["Maghrib"], "Maghrib")
        assertNear("18:28", day.timings["Isha"], "Isha")
        assertEquals("2026-12-29", day.dateKey)
        assertEquals(LocalPrayerTimes.METHOD_ID, day.methodId)
    }

    @Test fun summerTimeMovesTheClockAnHour() {
        // Egypt keeps summer time: on 21 June Cairo is UTC+3, so Maghrib lands near 20:00 and not 19:00.
        val day = LocalPrayerTimes.day(cairo.first, cairo.second, LocalDate.of(2026, 6, 21), zone)!!
        assertNear("04:08", day.timings["Fajr"], "Fajr")
        assertNear("19:59", day.timings["Maghrib"], "Maghrib")
    }

    @Test fun hanafiAsrIsLaterThanShafii() {
        val date = LocalDate.of(2026, 12, 29)
        val shafii = LocalPrayerTimes.day(cairo.first, cairo.second, date, zone, 1.0)!!.timings["Asr"]!!
        val hanafi = LocalPrayerTimes.day(cairo.first, cairo.second, date, zone, 2.0)!!.timings["Asr"]!!
        assertTrue(minutes(hanafi) > minutes(shafii) + 30)
    }

    @Test fun aWholeMonthIsSixTimesADayInOrder() {
        val month = LocalPrayerTimes.month(cairo.first, cairo.second, YearMonth.of(2027, 2), zone)
        assertEquals(28, month.size)
        for (d in month) {
            val order = listOf("Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha").map { minutes(d.timings[it]!!) }
            assertEquals(order.sorted(), order)
        }
    }

    @Test fun nonsenseCoordinatesGiveNoDay() {
        assertNull(LocalPrayerTimes.day(Double.NaN, 31.0, LocalDate.of(2026, 12, 29), zone))
        assertNull(LocalPrayerTimes.day(80.0, 31.0, LocalDate.of(2026, 12, 29), zone))
    }
}
