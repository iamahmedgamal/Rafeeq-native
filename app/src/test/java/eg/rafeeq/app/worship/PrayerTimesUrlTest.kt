package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The AlAdhan query, checked against the query the web app itself builds.
 *
 * Every expected string below was produced by the shipped web builder (src/utils/prayerCalendar.js at 68a7af1) for
 * the same inputs, by running it and recording the URL it asked for. So this compares the two apps, not the builder
 * against a URL written by hand.
 */
class PrayerTimesUrlTest {

    @Test
    fun `an Egyptian city keeps the Survey Authority method, as the web does`() {
        assertEquals(
            "https://api.aladhan.com/v1/calendar?month=2&year=2026&method=5&latitude=30.0444&longitude=31.2357",
            PrayerTimesUrl.calendarUrl("Cairo", byGps = false, year = 2026, month = 2),
        )
    }

    @Test
    fun `a device fix sends no method, so the provider applies the country's own`() {
        assertEquals(
            "https://api.aladhan.com/v1/calendar?month=2&year=2026&latitude=24.7136&longitude=46.6753",
            PrayerTimesUrl.calendarUrl(null, byGps = true, lat = 24.7136, lng = 46.6753, year = 2026, month = 2),
        )
    }

    @Test
    fun `a picked city under a country sends that country's method with the city's coordinates`() {
        val sa = PrayerCountryTables.country("SA")!!
        val riyadh = PrayerCountryTables.city("SA", "\u0627\u0644\u0631\u064a\u0627\u0636")!!
        assertEquals(4, sa.method)
        assertEquals(
            "https://api.aladhan.com/v1/calendar?month=2&year=2026&method=4&latitude=24.68773&longitude=46.72185",
            PrayerTimesUrl.calendarUrl(null, byGps = true, lat = riyadh.lat, lng = riyadh.lng, year = 2026, month = 2, method = sa.method),
        )
    }

    @Test
    fun `a country picked without a city uses the country row's own city`() {
        val sa = PrayerCountryTables.country("SA")!!
        assertEquals(
            "https://api.aladhan.com/v1/calendar?month=2&year=2026&method=4&latitude=21.49012&longitude=39.18624",
            PrayerTimesUrl.calendarUrl(null, byGps = true, lat = sa.lat, lng = sa.lng, year = 2026, month = 2, method = sa.method),
        )
    }

    @Test
    fun `a device fix without coordinates cannot build a request`() {
        assertNull(PrayerTimesUrl.calendarUrl(null, byGps = true, lat = null, lng = null, year = 2026, month = 2))
    }

    @Test
    fun `every country can build a request with its own method and coordinates`() {
        assertTrue(PrayerCountryTables.COUNTRIES.size >= 250)
        for (row in PrayerCountryTables.COUNTRIES) {
            assertTrue("${row.code} has no method", row.method in 0..99)
            assertTrue("${row.code} has no latitude", row.lat.isFinite() && row.lat in -90.0..90.0)
            assertTrue("${row.code} has no longitude", row.lng.isFinite() && row.lng in -180.0..180.0)
            val url = PrayerTimesUrl.calendarUrl(null, byGps = true, lat = row.lat, lng = row.lng, year = 2026, month = 2, method = row.method)
            assertTrue("${row.code} built no url", url != null && url.contains("&method=${row.method}&latitude="))
        }
    }
}
