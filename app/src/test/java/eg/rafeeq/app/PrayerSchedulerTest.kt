package eg.rafeeq.app

import eg.rafeeq.app.notif.PrayerScheduler
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.QuietHours
import eg.rafeeq.app.worship.PrayerDay
import org.junit.Assert.assertEquals
import org.junit.Test

/** Rules from utils/notificationPrefs.js writeWorshipNotifications: off prayers skipped, past times skipped, ids 9200+day*5+i. */
class PrayerSchedulerTest {
    private fun day(d: String) = PrayerDay(d, "Africa/Cairo", linkedMapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25"))
    private fun prefs(prayers: Map<String, String>, style: String = "voice") = NotifPrefs(prayers, style, "cairo_abdulbasit", "tone1", true, true, true, true, false, QuietHours(), emptyMap())

    @Test fun planSkipsOffAndPast() {
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        // 12:00 Cairo on 2026-12-04: Fajr and Dhuhr are past, the other three are ahead.
        val now = java.time.Instant.parse("2026-12-04T10:00:00Z").toEpochMilli()
        val p = PrayerScheduler.plan(listOf(day("2026-12-04")), prefs(all), now)
        assertEquals(listOf(9202, 9203, 9204), p.map { it.id })
        assertEquals(listOf("Asr", "Maghrib", "Isha"), p.map { it.prayer })
        assertEquals(listOf(false, false, false), p.map { it.silent })
    }

    @Test fun offAndSilentAndSecondDay() {
        val custom = mapOf("Fajr" to "off", "Dhuhr" to "silent", "Asr" to "adhan", "Maghrib" to "off", "Isha" to "adhan")
        val now = java.time.Instant.parse("2026-12-03T10:00:00Z").toEpochMilli() // 12:00 Cairo on the 3rd: whole 4th still ahead
        val p = PrayerScheduler.plan(listOf(day("2026-12-04")), prefs(custom, "voice"), now)
        assertEquals(listOf(9201, 9202, 9204), p.map { it.id })
        assertEquals(listOf(true, false, false), p.map { it.silent })
        val two = PrayerScheduler.plan(listOf(day("2026-12-04"), day("2026-12-05")), prefs(custom), now)
        assertEquals(6, two.size)
        assertEquals(listOf(9201, 9202, 9204, 9206, 9207, 9209), two.map { it.id })
    }

    @Test fun silentStyleMakesEverythingSilent() {
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        val now = java.time.Instant.parse("2026-12-04T10:00:00Z").toEpochMilli()
        assertEquals(listOf(true, true, true), PrayerScheduler.plan(listOf(day("2026-12-04")), prefs(all, "silent"), now).map { it.silent })
    }

    @Test fun globalCityAlarmsFireInThatCitysOwnZone() {
        // Riyadh Fajr 05:01 Asia/Riyadh (UTC+3) is 02:01Z, never Cairo-shifted.
        val riyadh = PrayerDay("2026-12-07", "Asia/Riyadh", linkedMapOf("Fajr" to "05:01", "Dhuhr" to "11:44", "Asr" to "14:45", "Maghrib" to "17:04", "Isha" to "18:34"))
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        val now = java.time.Instant.parse("2026-12-06T20:00:00Z").toEpochMilli()
        val p = PrayerScheduler.plan(listOf(riyadh), prefs(all), now)
        assertEquals(java.time.Instant.parse("2026-12-07T02:01:00Z").toEpochMilli(), p.first().atMillis)
    }

    @Test fun aDayWithNoSunriseRowStillPlansEveryPrayer() {
        // The provider's sunrise row can be missing; the scheduler never rings for sunrise, so its
        // absence must not cost the user a whole day of alarms.
        val noSunrise = PrayerDay("2026-12-04", "Africa/Cairo", linkedMapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25"))
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        val now = java.time.Instant.parse("2026-12-04T00:00:00Z").toEpochMilli()
        val p = PrayerScheduler.plan(listOf(noSunrise), prefs(all), now)
        assertEquals(listOf(9200, 9201, 9202, 9203, 9204), p.map { it.id })
    }

    @Test fun aDayMissingAPrayerIsStillRejected() {
        val noIsha = PrayerDay("2026-12-04", "Africa/Cairo", linkedMapOf("Fajr" to "05:09", "Sunrise" to "06:41", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03"))
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        val now = java.time.Instant.parse("2026-12-04T00:00:00Z").toEpochMilli()
        assertEquals(emptyList<Int>(), PrayerScheduler.plan(listOf(noIsha), prefs(all), now).map { it.id })
    }

    /**
     * The cache holds the whole month from its first day, so the scheduler must pick the UPCOMING week and never
     * the first seven entries of the list.
     *
     * The bug this pins (21 Dec 2026, reported as «مفيش أي إشعار بيوصل من التطبيق خالص» on 2.12.0 build 462):
     * `plan` took `days.take(7)` from the cached month, i.e. the 1st to the 7th. From the 8th onward every one of
     * those days was already past, the plan came out empty, the scheduler cancelled every alarm and set none — the
     * phone was silent for the rest of the month, at every launch, boot and six-hourly refill.
     */
    @Test fun aMonthCachedFromItsFirstDayStillPlansTheUpcomingWeek() {
        val month = (1..31).map { d -> day("2026-12-%02d".format(d)) }
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        // 12:00 in Cairo on the 21st: the 1st-7th are all past, the 21st-27th are the window.
        val now = java.time.Instant.parse("2026-12-21T10:00:00Z").toEpochMilli()
        val p = PrayerScheduler.plan(month, prefs(all), now)
        // The 21st still has Asr, Maghrib and Isha ahead (3), then the 22nd-27th in full (6 days x 5).
        assertEquals(33, p.size)
        assertEquals(listOf(9202, 9203, 9204), p.take(3).map { it.id })
        // Asr on the 21st is 14:42 Cairo, never the 1st of the month.
        assertEquals(java.time.Instant.parse("2026-12-21T12:42:00Z").toEpochMilli(), p.first().atMillis)
        // The window ends on the 27th, the seventh upcoming day.
        assertEquals(9234, p.last().id)
        assertEquals("2026-12-27", java.time.Instant.ofEpochMilli(p.last().atMillis).atZone(java.time.ZoneId.of("Africa/Cairo")).toLocalDate().toString())
    }

    /**
     * A day that still has a prayer ahead is chosen even when it is not the first entry, and a day with nothing
     * ahead never consumes a slot: the window is "the next seven days that can still call to a prayer", not "the
     * next seven entries".
     *
     * This is what keeps a DST change, a travel timezone or a provider row after midnight from costing a day: the
     * old rule cut a day at 23:59, and a Maghrib written 24:03 belongs to the calendar day after its own dateKey.
     */
    @Test fun theWindowStartsAtTheFirstDayThatStillHasAPrayerAhead() {
        val days = listOf(day("2026-12-20"), day("2026-12-21"), day("2026-12-22"))
        val all = mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "adhan", "Maghrib" to "adhan", "Isha" to "adhan")
        // 21:00 in Cairo on the 21st: that day's Isha (18:25) is behind us, so the 21st has nothing left to call to.
        val now = java.time.Instant.parse("2026-12-21T19:00:00Z").toEpochMilli()
        val p = PrayerScheduler.plan(days, prefs(all), now)
        assertEquals(listOf(9200, 9201, 9202, 9203, 9204), p.map { it.id })
        assertEquals(
            "2026-12-22",
            java.time.Instant.ofEpochMilli(p.first().atMillis).atZone(java.time.ZoneId.of("Africa/Cairo")).toLocalDate().toString(),
        )
    }
}
