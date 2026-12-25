package eg.rafeeq.app.worship

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.TimeZone

/**
 * The prayer helpers read the clock of the SITE the timings belong to, not the clock of the phone (main, 25 Dec).
 *
 * The five helpers used `ZoneId.systemDefault()`, so a phone left on Cairo while the timings are Riyadh's answered
 * about a different moment than the one the user is standing in. Each one now takes an optional zone and falls back
 * to the device zone only when the caller genuinely has no site to name.
 *
 * The device in these tests is Cairo on purpose: that is the case that was broken, a traveller whose phone never
 * changed.
 */
class WorshipZoneTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val riyadh = ZoneId.of("Asia/Riyadh")

    // The same five names PrayerCalendar.PRAYER_LIST carries, with a Dhuhr that falls between the two clocks below.
    private val timings = mapOf(
        "Fajr" to "05:00", "Dhuhr" to "12:30", "Asr" to "15:30", "Maghrib" to "18:00", "Isha" to "19:30",
    )

    private lateinit var original: TimeZone

    @Before fun deviceIsOnCairo() {
        original = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone(cairo))
    }

    @After fun restoreDeviceZone() {
        TimeZone.setDefault(original)
    }

    @Test fun theNextPrayerIsReadOnTheSitesClock() {
        // 10:00Z is 12:00 in Cairo and 13:00 in Riyadh: Dhuhr (12:30) is still ahead in Cairo, already past in Riyadh.
        val now = Instant.parse("2026-12-25T10:00:00Z")

        assertEquals("Cairo: Dhuhr is next", "Dhuhr", WorshipHelpers.getNextPrayer(timings, now, timings, cairo)?.key)
        assertEquals("Riyadh: Dhuhr has passed, Asr is next", "Asr", WorshipHelpers.getNextPrayer(timings, now, timings, riyadh)?.key)
        assertEquals("no zone named: the device zone answers", "Dhuhr", WorshipHelpers.getNextPrayer(timings, now, timings)?.key)
    }

    @Test fun theDateKeyIsReadOnTheSitesClock() {
        // 21:30Z is still the 25th in Cairo and already the 26th in Riyadh.
        val now = Instant.parse("2026-12-25T21:30:00Z")

        assertEquals("2026-12-25", WorshipHelpers.formatDateKey(now, cairo))
        assertEquals("2026-12-26", WorshipHelpers.formatDateKey(now, riyadh))
        assertNotEquals(WorshipHelpers.formatDateKey(now, cairo), WorshipHelpers.formatDateKey(now, riyadh))
    }

    @Test fun theIntervalProgressIsReadOnTheSitesClock() {
        val now = Instant.parse("2026-12-25T10:00:00Z")
        val inCairo = WorshipHelpers.getPrayerIntervalProgress(timings, now, timings, cairo)
        val inRiyadh = WorshipHelpers.getPrayerIntervalProgress(timings, now, timings, riyadh)

        assertEquals("Cairo is inside the Fajr-to-Dhuhr interval", "Dhuhr", inCairo?.nextKey)
        assertEquals("Riyadh is inside the Dhuhr-to-Asr interval", "Asr", inRiyadh?.nextKey)
    }
}
