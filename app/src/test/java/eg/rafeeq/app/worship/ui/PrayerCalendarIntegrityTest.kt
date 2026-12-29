package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.core.Http
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.PrayerCalendarCoverage
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PrayerCalendarIntegrityTest {
    private fun row(date: String = "25-12-2026", zone: String? = "Europe/London"): JSONObject =
        JSONObject().put("date", JSONObject().put("gregorian", JSONObject().put("date", date)))
            .put("timings", JSONObject(mapOf("Fajr" to "06:00", "Sunrise" to "08:00",
                "Dhuhr" to "12:00", "Asr" to "14:00", "Maghrib" to "16:00", "Isha" to "18:00")))
            .put("meta", JSONObject().apply { if (zone != null) put("timezone", zone) })

    private fun payload(vararg days: JSONObject): JSONObject = JSONObject().put("data", JSONArray(days.toList()))

    private class Fixture(private val first: JSONObject?, private val second: JSONObject? = null) : Http {
        var count = 0
        override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? =
            if (count++ == 0) first else second
        override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
    }

    private suspend fun coordinate(vararg days: JSONObject) =
        HttpPrayerTimesSource(Fixture(payload(*days)), byGps = true, lat = 51.5, lng = -0.1)
            .month(null, 2026, 12)

    @Test fun coordinateMonthRequiresKnownZone() = runBlocking {
        assertNull(coordinate(row(zone = null)))
        assertNull(coordinate(row(zone = "not/a/zone")))
        assertEquals("Europe/London", coordinate(row())!!.single().timezone)
    }

    @Test fun datesMustBeRealUniqueAndFromRequestedMonth() = runBlocking {
        assertNull(coordinate(row("31-02-2026")))
        assertNull(coordinate(row("01-01-2027")))
        assertNull(coordinate(row(), row()))
        assertEquals(listOf("2026-12-25", "2026-12-26"),
            coordinate(row(), row("26-12-2026"))!!.map { it.dateKey })
    }

    @Test fun mixedZonesCannotBecomeOneCalendar() = runBlocking {
        assertNull(coordinate(row(), row("26-12-2026", "America/New_York")))
    }

    @Test fun explicitEgyptLocationCanSupplyItsKnownZone() = runBlocking {
        val source = HttpPrayerTimesSource(Fixture(payload(row(zone = null))))
        assertEquals("Africa/Cairo", source.month("Cairo", 2026, 12)!!.single().timezone)
        assertNull(HttpPrayerTimesSource(Fixture(payload(row()))).month("Cairo", 2026, 12))
    }

    @Test fun malformedNextMonthDoesNotPoisonValidCurrentMonth() = runBlocking {
        val source = HttpPrayerTimesSource(Fixture(payload(row()), payload(row("01-02-2027"))),
            byGps = true, lat = 51.5, lng = -0.1)
        assertEquals(listOf("2026-12-25"), source.month(null, 2026, 12)!!.map { it.dateKey })
    }

    @Test fun cancellationIsNotAnOfflineResult() = runBlocking {
        val http = object : Http {
            override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? =
                throw CancellationException("superseded")
            override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
        }
        try {
            HttpPrayerTimesSource(http).month("Cairo", 2026, 12)
            fail("cancelled request must not report an offline fallback")
        } catch (expected: CancellationException) {
            assertEquals("superseded", expected.message)
        }
    }

    @Test fun cacheNeedsTodayNotJustTomorrow() {
        val today = "2026-12-25"
        assertFalse(PrayerCalendarCoverage.coversToday(listOf(PrayerDay("2026-12-26")), today))
        assertFalse(PrayerCalendarCoverage.coversToday(emptyList(), today))
        assertTrue(PrayerCalendarCoverage.coversToday(listOf(PrayerDay(today), PrayerDay("2026-12-26")), today))
    }

    @Test fun publicationChoosesExactProviderLocalDate() {
        val now = Instant.parse("2026-12-25T23:30:00Z")
        val todayLondon = PrayerDay("2026-12-25", "Europe/London")
        val tomorrowLondon = PrayerDay("2026-12-26", "Europe/London")
        assertEquals(todayLondon, PrayerCalendarCoverage.currentDay(listOf(todayLondon, tomorrowLondon), now))
        assertNull(PrayerCalendarCoverage.currentDay(listOf(tomorrowLondon), now))
        val cairo = PrayerDay("2026-12-26", "Africa/Cairo")
        assertEquals(cairo, PrayerCalendarCoverage.currentDay(listOf(cairo), now))
    }

    @Test fun noAnswerAtAllIsComputedOnThePhoneForAnEgyptianCity() = runBlocking {
        val days = HttpPrayerTimesSource(Fixture(null)).month("Cairo", 2026, 12)!!
        assertEquals(31 + 31, days.size)
        assertEquals("Africa/Cairo", days.first().timezone)
    }

    @Test fun noAnswerAbroadStaysMissing() = runBlocking {
        assertNull(HttpPrayerTimesSource(Fixture(null), byGps = true, lat = 51.5, lng = -0.1).month(null, 2026, 12))
    }
}
