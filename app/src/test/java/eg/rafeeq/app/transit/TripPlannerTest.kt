package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trip planner parity with web src/utils/tripPlanner.js: same matching, same
 * ordering, same honesty rules (no invented times, microbus never a fare).
 * Rows here are shape fixtures only, not real schedules or prices.
 */
class TripPlannerTest {

    private fun repo(): TransitRepo {
        fun row(vararg pairs: Pair<String, Any?>): JMap = linkedMapOf(*pairs)
        val root: JMap = linkedMapOf(
            "TRAINS" to listOf(
                row("no" to "1", "type" to "مكيف", "dep" to "01:00 م", "arr" to "09:00 م",
                    "stops" to listOf("رمسيس", "المنيا", "سوهاج")),
                row("no" to "2", "type" to "روسي", "dep" to "غير مؤكد", "arr" to "غير مؤكد",
                    "stops" to listOf("القاهرة", "أسيوط", "سوهاج")),
                row("no" to "3", "type" to "مكيف", "dep" to "07:00 م", "arr" to "07:05 ص",
                    "stops" to listOf("أسوان", "سوهاج", "رمسيس"))
            ),
            "INTERCITY_BUSES" to listOf(
                row("id" to "a", "company" to "سوبر جيت (الاتحاد العربي)", "from" to "القاهرة", "to" to "سوهاج"),
                row("id" to "b", "company" to "بلو باص (Blue Bus)", "from" to "سوهاج", "to" to "القاهرة")
            ),
            "MICROBUS_HUBS" to listOf(
                row("hub" to "موقف عبود (شبرا)", "city" to "القاهرة",
                    "routes" to listOf("الإسكندرية والبحيرة"), "fare" to "165", "sourceTier" to "official")
            ),
            "METRO_STATIONS" to listOf(
                row("name" to "الشهداء"), row("name" to "المعادي")
            )
        )
        return TransitRepo(root, emptyMap())
    }

    @Test fun cairoToSohagTrainsAndCoaches() {
        val plan = TripPlanner.plan(repo(), "القاهرة", "سوهاج", atMinutes = 600)
        assertEquals(2, plan.trains.size)
        // Cairo boarding stations match by their recorded names.
        assertEquals("رمسيس", plan.trains[0].boardAt)
        assertTrue(plan.trains[0].nextAfterDesired)
        // Unconfirmed departure sorts last, never guessed.
        assertNull(plan.trains.last().depAt)
        assertEquals(1, plan.coaches.size)
        assertTrue(plan.microbus.isEmpty())
        assertNull(plan.metroFrom)
    }

    @Test fun reverseIsItsOwnRoute() {
        val plan = TripPlanner.plan(repo(), "سوهاج", "القاهرة", atMinutes = 1200)
        assertEquals(1, plan.trains.size)
        assertEquals("سوهاج", plan.trains[0].boardAt)
        assertEquals(1, plan.coaches.size)
    }

    @Test fun metroOnlyForRealStations() {
        val plan = TripPlanner.plan(repo(), "رمسيس", "المعادي")
        assertEquals("الشهداء", plan.metroFrom)
        assertEquals("المعادي", plan.metroTo)
    }

    @Test fun microbusRoutesWithoutFare() {
        val plan = TripPlanner.plan(repo(), "القاهرة", "الإسكندرية")
        assertEquals(1, plan.microbus.size)
        assertEquals(listOf("الإسكندرية والبحيرة"), plan.microbus[0].routes)
    }

    @Test fun depMinutesParsesRecordedFormsOnly() {
        assertNull(TripPlanner.depMinutes("غير مؤكد"))
        assertEquals(19 * 60, TripPlanner.depMinutes("07:00 م"))
        assertEquals(45, TripPlanner.depMinutes("12:45 ص"))
        assertEquals(23 * 60 + 55, TripPlanner.depMinutes("23:55"))
    }

    @Test fun namedStationNeverReturnsAnotherStationOfItsCity() {
        // بشتيل is not in the fixture stops; رمسيس trains must not pose as it.
        assertTrue(TripPlanner.plan(repo(), "بشتيل", "سوهاج").trains.isEmpty())
        assertTrue(TripPlanner.plan(repo(), "القاهرة", "بشتيل").trains.isEmpty())
        // Exact places only: «المنيا الجديدة» is not «المنيا».
        assertTrue(TripPlanner.plan(repo(), "القاهرة", "المنيا الجديدة").trains.isEmpty())
        // Boarding mid-line: dep is the line origin's time, flagged as such.
        val mid = TripPlanner.plan(repo(), "المنيا", "سوهاج", atMinutes = 600)
        assertEquals(1, mid.trains.size)
        assertTrue(!mid.trains[0].boardIsOrigin)
        assertTrue(!mid.trains[0].nextAfterDesired)
    }

    @Test fun samePlaceAsksNothing() {
        val plan = TripPlanner.plan(repo(), "القاهرة", "القاهرة")
        assertTrue(plan.trains.isEmpty() && plan.coaches.isEmpty() && plan.microbus.isEmpty())
        assertTrue(TripPlanner.plannerPlaces(repo()).contains("سوهاج"))
    }
}
