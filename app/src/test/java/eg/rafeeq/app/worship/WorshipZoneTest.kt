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
 * The prayer card reads the clock of the SITE its timings belong to, not the clock of the phone (main, 25 Dec).
 *
 * The bug Ahmed reported was exactly this: a phone left on Cairo showing Riyadh's times, so the card counted down
 * to a prayer an hour off the one he was living in. The proof has to sit on the path the card actually reads -
 * [WorshipHelpers.getDatedPrayerState] - not on a helper beside it (main, 25 Dec: «التيست الوحيد اللي بيثبت إن
 * الكارت بيقرا توقيت الموقع لازم يكون على الدالة اللي بترسم الكارت»).
 *
 * The device in these tests is Cairo on purpose: that is the case that was broken, a traveller whose phone never
 * changed.
 */
class WorshipZoneTest {

    private val cairo = ZoneId.of("Africa/Cairo")
    private val riyadh = ZoneId.of("Asia/Riyadh")

    // The five names PrayerCalendar.PRAYER_LIST carries, with a Dhuhr that falls between the two clocks below.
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

    private fun day(timezone: String, gov: String, dateKey: String = "2026-12-25") = PrayerDay(
        dateKey = dateKey,
        timezone = timezone,
        timings = timings,
        gov = gov,
    )

    @Test
    fun theCardCountsDownToTheSitesNextPrayerNotThePhones() {
        // 10:00Z is 12:00 in Cairo and 13:00 in Riyadh: Dhuhr (12:30) is still ahead in Cairo, already past in Riyadh.
        val now = Instant.parse("2026-12-25T10:00:00Z")

        val inCairo = WorshipHelpers.getDatedPrayerState(day("Africa/Cairo", "القاهرة"), null, now)
        val inRiyadh = WorshipHelpers.getDatedPrayerState(day("Asia/Riyadh", "الرياض"), null, now)

        assertEquals("Cairo: Dhuhr is next", "Dhuhr", inCairo.next?.key)
        assertEquals("Riyadh: Dhuhr has passed, Asr is next", "Asr", inRiyadh.next?.key)
    }

    @Test
    fun anEgyptianPlaceReckonsInCairoWhateverZoneIsStampedOnIt() {
        // A stale foreign zone on an Egyptian day is the other half of the same report: the card must still read
        // Cairo, or the countdown runs an hour out for a place that never left Egypt.
        val now = Instant.parse("2026-12-25T10:00:00Z")
        val stale = WorshipHelpers.getDatedPrayerState(day("Asia/Riyadh", "القاهرة"), null, now)
        assertEquals("Dhuhr", stale.next?.key)
    }

    @Test
    fun theDayTheCardNamesIsTheSitesDay() {
        // 21:30Z is still the 25th in Cairo and already the 26th in Riyadh.
        val now = Instant.parse("2026-12-25T21:30:00Z")
        val inCairo = WorshipHelpers.getDatedPrayerState(day("Africa/Cairo", "القاهرة"), null, now)
        val inRiyadh = WorshipHelpers.getDatedPrayerState(day("Asia/Riyadh", "الرياض"), null, now)

        assertEquals("2026-12-25", inCairo.todayKey)
        assertEquals("2026-12-26", inRiyadh.todayKey)
        assertNotEquals(inCairo.todayKey, inRiyadh.todayKey)
    }
}
