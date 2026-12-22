package eg.rafeeq.app.worship

import eg.rafeeq.app.core.GeoFix
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** Whose date the screen calls today, on the boundary where Egypt's date and the place's date disagree. */
class PrayerTodayTest {

    /** 23:30 on 31 December in London, which is already 01:30 on 1 January in Cairo. */
    private val boundary: Instant = Instant.parse("2026-12-31T23:30:00Z")

    @Test
    fun `a picked country at half past eleven on 31 December keeps December`() {
        val place = PrayerPicker.resolve("GB", "لندن", "", null)
        val today = PrayerToday.today(boundary, place, "Europe/London", ZoneId.of("Europe/London"))
        assertEquals(LocalDate.of(2026, 12, 31), today)
        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2027, 1)), PrayerMonthWindow.months(today))
    }

    @Test
    fun `a picked country with no stored zone yet falls back to the device's date`() {
        val place = PrayerPicker.resolve("GB", "لندن", "", null)
        assertEquals(LocalDate.of(2026, 12, 31), PrayerToday.today(boundary, place, null, ZoneId.of("Europe/London")))
    }

    @Test
    fun `an Egyptian governorate keeps Egypt's date`() {
        val place = PrayerPicker.resolve("EG", "", "الجيزة", null)
        val today = PrayerToday.today(boundary, place, "Europe/London", ZoneId.of("Europe/London"))
        assertEquals(LocalDate.of(2027, 1, 1), today)
        assertEquals(listOf(YearMonth.of(2027, 1), YearMonth.of(2027, 2)), PrayerMonthWindow.months(today))
    }

    @Test
    fun `a device fix takes the date of where the phone is, not Cairo's`() {
        // 18:30 on 31 December in New York, which is already 01:30 on 1 January in Cairo. A device fix is the person
        // standing in New York, so the screen asks for and shows the 31st.
        val place = PrayerPicker.resolve("", "", "", GeoFix(40.7128, -74.0060))
        assertEquals(LocalDate.of(2026, 12, 31), PrayerToday.today(boundary, place, "America/New_York", ZoneId.of("America/New_York")))
    }

    @Test
    fun `a device fix with no stored zone yet falls back to the phone's zone`() {
        val place = PrayerPicker.resolve("", "", "", GeoFix(40.7128, -74.0060))
        assertEquals(LocalDate.of(2026, 12, 31), PrayerToday.today(boundary, place, null, ZoneId.of("America/New_York")))
    }

    @Test
    fun `a device fix in Egypt keeps Egypt's date`() {
        val place = PrayerPicker.resolve("", "", "", GeoFix(30.0444, 31.2357))
        assertEquals(LocalDate.of(2027, 1, 1), PrayerToday.today(boundary, place, "Africa/Cairo", ZoneId.of("Africa/Cairo")))
    }

    @Test
    fun `dhuhr reads zahran on every surface, never AM in Arabic`() {
        val before = eg.rafeeq.app.i18n.Strings.lang
        try {
            eg.rafeeq.app.i18n.Strings.lang = "ar"
            // SPEC CHANGED, 19 Dec, by a written decision (Ahmed via main): every time reads «ص» or «م». Dhuhr said «ظهرًا»
            // so that 11:52 would not read as pre-dawn, but one row in a different form read as an inconsistency in a
            // list of six, and consistency is what he asked for.
            assertEquals("11:52 ص", PrayerCalendar.formatPrayerTime("11:52", key = "Dhuhr"))
            assertEquals("11:52 AM", PrayerCalendar.formatPrayerTime("11:52", lang = "en", key = "Dhuhr"))
            assertEquals("5:13 ص", PrayerCalendar.formatPrayerTime("05:13", key = "Fajr"))
            assertEquals("11:52 ص", PrayerCalendar.formatPrayerTime("11:52"))
        } finally {
            eg.rafeeq.app.i18n.Strings.lang = before
        }
    }

    @Test
    fun `a stored timezone that is not a zone id is ignored`() {
        val place = PrayerPicker.resolve("GB", "لندن", "", null)
        assertEquals(LocalDate.of(2026, 12, 31), PrayerToday.today(boundary, place, "not/a-zone", ZoneId.of("Europe/London")))
    }
}
