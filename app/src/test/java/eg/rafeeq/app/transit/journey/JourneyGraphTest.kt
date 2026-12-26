package eg.rafeeq.app.transit.journey

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.LocalDate

class JourneyGraphTest {
    private val day = LocalDate.of(2026, 12, 25)
    private val stops = listOf(
        JourneyStop("A", "A", "A", 30.0, 31.0),
        JourneyStop("B", "Common", "Common", 30.001, 31.0),
        JourneyStop("B2", "Common", "Common", 30.0011, 31.0),
        JourneyStop("C", "C", "C", 30.002, 31.0),
    ).associateBy { it.id }
    private fun pattern(id: String, ids: List<String>, fare: Double? = 10.0, mask: Int = 127) =
        JourneyPattern(id, id, "CTA", id, id, id, mask, ids, fare, ids.indices.map { it * 10.0 })

    @Test fun exactDirectedTransfersNeverSameNameOrReverse() {
        val g = JourneyGraph(stops, listOf(pattern("first", listOf("A","B")), pattern("second", listOf("B","C"))), day, day)
        val path = g.search("A", setOf("C"), day, JourneyGraph.Order.CHEAPEST).journeys.single()
        assertEquals(2, path.boardings)
        assertEquals(20.0, path.rideMinutes!!, 0.001)
        assertEquals(20.0, path.fareEgp!!, 0.001)
        assertTrue(g.search("C", setOf("A"), day, JourneyGraph.Order.FEWEST_CHANGES).journeys.isEmpty())
        assertTrue(g.search("A", setOf("C"), day, JourneyGraph.Order.FEWEST_CHANGES, maxBoardings = 1).journeys.isEmpty())
        val falseName = JourneyGraph(stops, listOf(pattern("first", listOf("A","B")), pattern("other", listOf("B2","C"))), day, day)
        assertTrue(falseName.search("A", setOf("C"), day, JourneyGraph.Order.FEWEST_CHANGES).journeys.isEmpty())
    }

    @Test fun unknownFareNotFreeDateAndDayMaskRespected() {
        val g = JourneyGraph(stops, listOf(pattern("known", listOf("A","C")), pattern("unknown", listOf("A","C"), null),
            pattern("weekday", listOf("A","C"), 1.0, 79)), day, day)
        val found = g.search("A", setOf("C"), day, JourneyGraph.Order.CHEAPEST).journeys
        assertEquals("known", found.first().legs.first().pattern.id)
        assertNull(found.last().fareEgp)
        assertEquals(2, found.size) // Friday absent for Ground_Weekdays
        assertTrue(g.search("A", setOf("C"), day.plusDays(1), JourneyGraph.Order.CHEAPEST).journeys.isEmpty())
    }

    @Test fun realBundledFeedHaramToGizaProximityNotWalking() {
        val file = File("src/main/assets/" + JourneyFeed.ASSET)
        val feed = JourneyFeed.read(file.readText())!!
        assertEquals(2936, feed.graph.stops.size)
        val targets = feed.graph.nearby(30.0102, 31.2075)
        assertTrue(targets.any { it.stop.id == "2184" && it.straightLineMetres in 150..170 })
        assertTrue(targets.any { it.stop.id == "397" })
        val path = feed.graph.search("24", targets.map { it.stop.id }.toSet(), day, JourneyGraph.Order.FEWEST_CHANGES)
        assertTrue(path.journeys.any { q -> q.legs.any { it.board.id == "24" && it.alight.id == "397" } })
        assertTrue(feed.graph.nearby(26.5572, 31.6956).isEmpty()) // Sohag local coverage must not be invented
    }
}
