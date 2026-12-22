package eg.rafeeq.app.worship

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The five ways a high-latitude day could print a wrong minute, each pinned by a test that fails on the code as it
 * was on `fix/claude-pass`:
 *
 * 1. Fajr was computed from TOMORROW's sunrise and printed as today's (a 9-minute error at Tromsø in mid-May, 2
 *    minutes at 60°N in April): praying before the time.
 * 2. The written time went through the default locale, so an Arabic-locale phone got «٠١:٢٠» and the day was then
 *    read as "Fajr missing" and thrown away.
 * 3. «منتصف الليل» took both ends from the same night, so Fajr was tonight's middle printed as today's.
 * 4. Isha was floored and Sunrise rounded up: Isha could start 59s early, and the Fajr window ran 59s long.
 * 5. A day whose Isha is after midnight (24:30) dropped out of the upcoming list at 23:59 while that Isha was still
 *    ahead of the person.
 */
class PrayerTimesFixesTest {

    private val tromsoLat = 69.6492
    private val tromsoLng = 18.9553
    private val tromsoTz = "Europe/Oslo"

    private val helsinkiDay = mapOf(
        "Fajr" to "03:53", "Sunrise" to "03:53", "Dhuhr" to "13:22",
        "Asr" to "18:30", "Maghrib" to "22:52", "Isha" to "00:20",
    )

    private fun minutesOf(value: String): Int {
        val parts = value.split(":")
        return parts[0].toInt() * 60 + parts[1].substring(0, 2).toInt()
    }

    private fun clock(minutes: Double, up: Boolean): String {
        val total = if (up) kotlin.math.ceil(minutes - 1e-9).toInt() else kotlin.math.floor(minutes).toInt()
        val wrapped = Math.floorMod(total, 1440)
        val hour = if (total < 0) wrapped / 60 else total / 60
        return "%02d:%02d".format(Locale.ROOT, hour, wrapped % 60)
    }

    /**
     * The day the provider answers with when the sun never reaches 18°: it sends the sunrise for Fajr, and an Isha it
     * cannot place. Everything else on the day is the sun's own, so the day is internally consistent and the only
     * thing the rule has to repair is Fajr and Isha.
     */
    private fun providerDay(date: String, lat: Double, lng: Double, tz: String): Map<String, String> {
        val sun = PrayerSolar.solarDay(date, lat, lng, tz)!!
        val sunrise = sun.sunrise!!
        val sunset = sun.sunset!!
        return mapOf(
            "Fajr" to clock(sunrise, false),
            "Sunrise" to clock(sunrise, false),
            "Dhuhr" to clock(sun.transit, false),
            "Asr" to clock(sun.timeAtAsr(1)!!, false),
            "Maghrib" to clock(sunset, false),
            "Isha" to clock(sunset + 20.0, false),
        )
    }

    /** Fajr the way it has to be computed: today's sunrise less a portion of the night that ended this morning. */
    private fun anchoredFajr(date: String, lat: Double, lng: Double, tz: String, portion: Int): Double {
        val today = PrayerSolar.solarDay(date, lat, lng, tz)!!
        val yesterday = PrayerSolar.solarDay(java.time.LocalDate.parse(date).minusDays(1).toString(), lat, lng, tz)!!
        val nightPrev = 1440 - yesterday.sunset!! + today.sunrise!!
        return today.sunrise!! - nightPrev / portion
    }

    /** Fajr the way it used to be: tomorrow's sunrise less a portion of tonight, which is tomorrow's Fajr. */
    private fun tomorrowsFajr(date: String, lat: Double, lng: Double, tz: String, portion: Int): Double {
        val span = HighLatitude.nightSpan(date, lat, lng, tz)!!
        return span.sunriseNext - span.night / portion
    }

    @Test
    fun `fajr is today's sunrise less a seventh of the night that ended today`() {
        val date = "2026-05-15"
        val day = providerDay(date, tromsoLat, tromsoLng, tromsoTz)
        val result = HighLatitude.apply(day, date, tromsoLat, tromsoLng, tromsoTz, HighLatitudeRule.SEVENTH)

        assertEquals("seventh", result.applied)
        assertEquals("", result.warning)
        val printed = minutesOf(result.timings["Fajr"]!!)
        val anchored = anchoredFajr(date, tromsoLat, tromsoLng, tromsoTz, 7)
        val tomorrows = tomorrowsFajr(date, tromsoLat, tromsoLng, tromsoTz, 7)
        assertTrue("anchored to today's sunrise: printed $printed, anchored $anchored", kotlin.math.abs(printed - anchored) <= 1.0)
        assertTrue(
            "not tomorrow's Fajr: printed $printed, tomorrow's $tomorrows",
            printed >= tomorrows + 1.0,
        )
        assertTrue("the repaired day is in order", HighLatitude.orderProblems(result.timings).isEmpty())
        assertTrue(HighLatitude.dayUsable(PrayerDay(date, tromsoTz, result.timings, highLatitude = result.applied)))
    }

    @Test
    fun `middle takes fajr from the night that ended today, not from tonight`() {
        val date = "2026-05-15"
        val day = providerDay(date, tromsoLat, tromsoLng, tromsoTz)
        val result = HighLatitude.apply(day, date, tromsoLat, tromsoLng, tromsoTz, HighLatitudeRule.MIDDLE)

        assertEquals("middle", result.applied)
        assertEquals("", result.warning)
        val printed = minutesOf(result.timings["Fajr"]!!)
        val anchored = anchoredFajr(date, tromsoLat, tromsoLng, tromsoTz, 2)
        val tomorrows = tomorrowsFajr(date, tromsoLat, tromsoLng, tromsoTz, 2)
        assertTrue("anchored to today's sunrise: printed $printed, anchored $anchored", kotlin.math.abs(printed - anchored) <= 1.0)
        assertTrue("not tonight's middle: printed $printed, tonight's $tomorrows", printed >= tomorrows + 1.0)
        // Isha is tonight's middle, so the two ends are a night apart in real time, never one instant.
        assertTrue(HighLatitude.orderProblems(result.timings).isEmpty())
        assertTrue(minutesOf(result.timings["Isha"]!!) - printed > 1200)
    }

    @Test
    fun `a rule that puts both ends on one clock minute a day apart is a usable day`() {
        // At midsummer the middle of the night is the same clock minute every night, so «منتصف الليل» can put Fajr and
        // Isha on 01:22 and 25:22: two real times, twenty-four hours apart.
        val produced = mapOf(
            "Fajr" to "01:22", "Sunrise" to "03:53", "Dhuhr" to "13:22",
            "Asr" to "18:30", "Maghrib" to "23:52", "Isha" to "25:22",
        )
        assertTrue(
            "a rule's own answer is ordered",
            HighLatitude.orderProblems(produced, allowDayApart = true).isEmpty(),
        )
        assertTrue(
            HighLatitude.dayUsable(PrayerDay("2026-06-21", "Europe/Helsinki", produced, highLatitude = "middle")),
        )
        // The same shape coming from the provider is the Tromsø placeholder: one minute for two prayers, and the day
        // must stay refused.
        assertFalse(
            "a provider repeating one minute is still refused",
            HighLatitude.dayUsable(PrayerDay("2026-06-21", "Europe/Helsinki", produced)),
        )
    }

    @Test
    fun `isha never starts before its computed minute and sunrise never runs past it`() {
        val result = HighLatitude.apply(
            helsinkiDay, "2026-06-21", 60.1699, 24.9384, "Europe/Helsinki", HighLatitudeRule.NEAREST,
        )
        assertEquals("nearest", result.applied)
        // Sunrise ends the Fajr window, so it rounds down; Isha is a start, so it rounds up. The old code had both
        // the wrong way round: 04:06 and 23:25.
        assertEquals("04:05", result.timings["Sunrise"])
        assertEquals("23:26", result.timings["Isha"])
    }

    @Test
    fun `an arabic-locale phone still writes an ascii time`() {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val result = HighLatitude.apply(
                helsinkiDay, "2026-06-21", 60.1699, 24.9384, "Europe/Helsinki", HighLatitudeRule.SEVENTH,
            )
            // Before: «٠٣:١١» and «٢٣:٣٤», which every reader of the day (a \d regex) then read as "Fajr missing".
            assertEquals("", result.warning)
            assertEquals("03:11", result.timings["Fajr"])
            assertEquals("23:34", result.timings["Isha"])
            assertTrue(HighLatitude.orderProblems(result.timings).isEmpty())
            val arabicIndic = Regex("[\\u0660-\\u0669]")
            assertTrue(
                "no Arabic-Indic digits in a time that is parsed back",
                result.timings.values.none { arabicIndic.containsMatchIn(it) },
            )
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun `a day whose isha is after midnight stays ahead until that isha`() {
        val day = PrayerDay(
            "2026-06-21", "Europe/Helsinki",
            mapOf(
                "Fajr" to "01:22", "Sunrise" to "03:53", "Dhuhr" to "13:22",
                "Asr" to "18:30", "Maghrib" to "23:52", "Isha" to "24:30",
            ),
            highLatitude = "seventh",
        )
        // 00:10 the next morning in Helsinki: 23:59 has passed, the 24:30 Isha has not.
        val justAfterMidnight = Instant.parse("2026-06-21T21:10:00Z")
        assertEquals(1, PrayerCalendar.upcomingPrayerDays(listOf(day), justAfterMidnight).size)
        // The evening before, it is ahead for the ordinary reason.
        assertEquals(1, PrayerCalendar.upcomingPrayerDays(listOf(day), Instant.parse("2026-06-21T17:00:00Z")).size)
        // And once its own last time has passed, the day is behind us.
        assertEquals(0, PrayerCalendar.upcomingPrayerDays(listOf(day), Instant.parse("2026-06-21T21:40:00Z")).size)
        assertEquals(
            Instant.parse("2026-06-21T21:30:00Z"), // 00:30 on the 22nd in Helsinki (UTC+3 in summer)
            PrayerCalendar.prayerInstant(day.dateKey, "24:30", ZoneId.of("Europe/Helsinki")),
        )
    }

    @Test
    fun `an ordinary day is still ahead after its last prayer and before midnight`() {
        // The day floor is 23:59, not the last prayer (review, 22 Dec): a Cairo day whose Isha is 20:00 used to leave
        // upcomingPrayerDays at 20:00, and anything reading the first item as "today" lost the day at Isha time.
        val day = PrayerDay(
            "2026-12-22", "Africa/Cairo",
            mapOf(
                "Fajr" to "05:21", "Sunrise" to "06:45", "Dhuhr" to "11:56",
                "Asr" to "14:56", "Maghrib" to "17:05", "Isha" to "18:25",
            ),
        )
        // 22:00 Cairo, two hours after Isha and well before midnight.
        val lateEvening = Instant.parse("2026-12-22T20:00:00Z")
        assertEquals(1, PrayerCalendar.upcomingPrayerDays(listOf(day), lateEvening).size)
        // And one minute into the next day it is behind us.
        val nextDay = Instant.parse("2026-12-22T22:01:00Z")
        assertEquals(0, PrayerCalendar.upcomingPrayerDays(listOf(day), nextDay).size)
    }

    @Before
    fun keepDefaultLocale() {
        // Nothing here may depend on the machine's locale; the locale test sets its own and restores it.
        Locale.setDefault(Locale.forLanguageTag("en-US"))
    }

    @After
    fun restoreNothing() {
    }
}
