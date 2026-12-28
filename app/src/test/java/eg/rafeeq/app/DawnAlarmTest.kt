package eg.rafeeq.app

import eg.rafeeq.app.dawn.DawnAlarmPolicy
import eg.rafeeq.app.notif.PrayerScheduler
import eg.rafeeq.app.worship.PrayerDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The two rules the Fajr alarm stands on: the instant comes from the same cached days the prayer alarms read, and
 * a fire that arrives late surfaces nothing.
 *
 * Both are pure on purpose — no phone, no AlarmManager, no receiver — so a change that breaks either one fails here
 * instead of on someone's first morning.
 */
class DawnAlarmTest {

    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")

    private fun day(key: String, fajr: String) =
        PrayerDay(dateKey = key, timezone = "Africa/Cairo", timings = mapOf("fajr" to fajr))

    private fun at(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(cairo).toInstant().toEpochMilli()

    @Test fun theNextFajrIsTheFirstOneAheadAndNeverOneAlreadyPast() {
        val days = listOf(day("2026-12-28", "05:00"), day("2026-12-29", "05:01"), day("2026-12-30", "05:02"))
        val next = PrayerScheduler.nextFajrMillis(days, at(28, 12, 0), cairo)
        assertNotNull(next)
        assertEquals(at(29, 5, 1), next)
    }

    @Test fun withNoFajrAheadNothingIsInvented() {
        val days = listOf(day("2026-12-27", "05:00"))
        assertNull(PrayerScheduler.nextFajrMillis(days, at(28, 12, 0), cairo))
    }

    @Test fun aDayTheHighLatitudeRuleCannotStandBehindIsSkipped() {
        val warned = PrayerDay(
            dateKey = "2026-12-29", timezone = "Africa/Cairo",
            timings = mapOf("fajr" to "05:01"), timeWarning = "المواقيت مش مؤكدة",
        )
        val days = listOf(warned, day("2026-12-30", "05:02"))
        assertEquals(at(30, 5, 2), PrayerScheduler.nextFajrMillis(days, at(28, 12, 0), cairo))
    }

    @Test fun aFireInsideTheGraceWindowSurfaces() {
        val scheduled = at(29, 5, 0)
        assertTrue(DawnAlarmPolicy.shouldSurface(scheduled, scheduled))
        assertTrue(DawnAlarmPolicy.shouldSurface(scheduled, scheduled + 14 * 60 * 1000L))
    }

    @Test fun aFirePastTheGraceWindowSurfacesNothing() {
        val scheduled = at(29, 5, 0)
        assertFalse(DawnAlarmPolicy.shouldSurface(scheduled, scheduled + 16 * 60 * 1000L))
        assertFalse(DawnAlarmPolicy.shouldSurface(scheduled, scheduled + 4 * 60 * 60 * 1000L))
    }

    @Test fun anIntentThatLostItsInstantStillRings() {
        assertTrue(DawnAlarmPolicy.shouldSurface(0L, at(29, 5, 0)))
    }
}
