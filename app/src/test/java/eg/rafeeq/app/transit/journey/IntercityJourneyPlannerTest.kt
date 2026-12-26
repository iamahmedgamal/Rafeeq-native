package eg.rafeeq.app.transit.journey

import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.unified.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.Instant

class IntercityJourneyPlannerTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val stops = mapOf("origin" to JourneyStop("origin","origin","origin",30.0,31.0),
        "near" to JourneyStop("near","near","near",30.01,31.0))
    private val graph = JourneyGraph(stops, listOf(JourneyPattern("path","r","CTA","line","line","line",127,
        listOf("origin","near"),10.0,listOf(0.0,15.0))), day, day)
    private fun departure(minute: Int) = UnifiedDeparture(
        "fixture","bus","fixture",UnifiedMode.BUS,"terminal","other terminal",day.atStartOfDay().plusMinutes(minute.toLong()),
        day.atStartOfDay().plusHours(5),120,100.0,false,UnifiedSeats.Count(5),
        UnifiedBooking("https://example.test",UnifiedBooking.Kind.BOOK),DepartureOrigin.LIVE,
        UnifiedTripPayload.Coach(BusTrip("fixture","bus",fromName="terminal",toName="other terminal",bookable=true,
            fromLatitude=30.011,fromLongitude=31.0,toLatitude=26.5572,toLongitude=31.6956),"1","2"),
        Instant.parse("2026-12-25T03:00:00Z"),"https://example.test",
    )

    @Test fun knownAccessDoesNotInventSohagLastMileOrAllInFare() {
        val c = IntercityJourneyPlanner.combine(graph,listOf(departure(120)),
            IntercityJourneyPlanner.LocalEnd("origin",false), IntercityJourneyPlanner.LocalEnd("origin",false),
            day,JourneyGraph.Order.FEWEST_CHANGES).candidates.single()
        assertEquals(IntercityJourneyPlanner.EndKind.LOCAL_PATH,c.before.kind)
        assertEquals("near",c.before.nearby!!.stop.id)
        assertTrue(c.before.nearby!!.straightLineMetres > 0)
        assertEquals(IntercityJourneyPlanner.EndKind.NO_LOCAL_PATH,c.after.kind)
        assertNull(c.listedFare)
        assertEquals(110.0,c.knownFareSubtotal!!,0.001)
    }

    @Test fun prunedLocalSearchIsNotEvidenceThatNoPathExists() {
        val extra = JourneyStop("detour", "detour", "detour", 30.02, 31.0)
        val limitedGraph = JourneyGraph(stops + (extra.id to extra), (1..5).map { i ->
            JourneyPattern("alternative$i", "route$i", "CTA", "line", "line", "line", 127,
                listOf("origin", "detour"), 10.0, listOf(0.0, 15.0))
        }, day, day)
        val target = IntercityJourneyPlanner.Terminal("terminal", "terminal", 30.01, 31.0)
        val end = IntercityJourneyPlanner.LocalEnd("origin", false)
        val limited = limitedGraph.search("origin", setOf("near"), day, JourneyGraph.Order.FEWEST_CHANGES)
        assertTrue(limited.journeys.isEmpty())
        assertTrue(limited.limitReached)
        val result = IntercityJourneyPlanner.access(limitedGraph, end, target, day, true, JourneyGraph.Order.FEWEST_CHANGES)
        assertEquals(IntercityJourneyPlanner.EndKind.SEARCH_LIMIT, result.kind)
        assertTrue(result.limitReached)
        val disconnected = JourneyGraph(stops, emptyList(), day, day)
        assertEquals(IntercityJourneyPlanner.EndKind.NO_LOCAL_PATH,
            IntercityJourneyPlanner.access(disconnected, end, target, day, true, JourneyGraph.Order.FEWEST_CHANGES).kind)
    }

    @Test fun readinessExcludesImpossibleEarlierDepartureAndWarnsAboutEstimate() {
        val answer = IntercityJourneyPlanner.combine(graph,listOf(departure(80), departure(95)),
            IntercityJourneyPlanner.LocalEnd("origin",false),IntercityJourneyPlanner.LocalEnd(null,true),
            day,JourneyGraph.Order.RIDE_TIME, readyMinute=90).candidates.single()
        assertEquals(IntercityJourneyPlanner.Connection.ESTIMATED_RIDE_EXCEEDS_AVAILABLE,answer.connection)
    }
}
