package eg.rafeeq.app.transit.unified

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The boundary of the one rule the results list orders by (main, 24 Dec). A row of three numbers stands in for a
 * trip: the rule is about the numbers, not about the screen, and the screen has no test that can see a swap.
 */
class UnifiedResultOrderTest {

    private data class Row(val name: String, val minute: Int?, val duration: Int?, val fare: Double?)

    private val keys = UnifiedResultOrder.Keys<Row>(
        minutesOfDay = { it.minute },
        durationMinutes = { it.duration },
        fare = { it.fare },
        operator = { it.name },
    )

    private val slowCheap = Row("A", 7 * 60, 300, 40.0)
    private val fastDear = Row("B", 9 * 60, 120, 120.0)
    private val mid = Row("C", 8 * 60, 200, 80.0)

    @Test fun balancedTradeoffUsesKnownFareAndDurationOnly() {
        val balanced = Row("D", 8 * 60, 150, 55.0)
        val unknown = Row("unknown", 6 * 60, 30, null)
        val result = UnifiedResultOrder.apply(listOf(slowCheap, fastDear, balanced, unknown), null, UnifiedResultOrder.Mode.Balanced, keys)
        assertEquals(listOf("D", "A", "B", "unknown"), result.map { it.name })
    }

    @Test fun fastestSortsByDuration() {
        val out = UnifiedResultOrder.apply(listOf(slowCheap, fastDear, mid), null, UnifiedResultOrder.Mode.Fastest, keys)
        assertEquals(listOf("B", "C", "A"), out.map { it.name })
    }

    @Test fun cheapestSortsByFare() {
        val out = UnifiedResultOrder.apply(listOf(slowCheap, fastDear, mid), null, UnifiedResultOrder.Mode.Cheapest, keys)
        assertEquals(listOf("A", "C", "B"), out.map { it.name })
    }

    @Test fun nearestSortsByDepartureClock() {
        val out = UnifiedResultOrder.apply(listOf(fastDear, mid, slowCheap), null, UnifiedResultOrder.Mode.Nearest, keys)
        assertEquals(listOf("A", "C", "B"), out.map { it.name })
    }

    @Test fun aRowWithNoDepartureIsNeverDroppedAndSortsLast() {
        val unknown = Row("Z", null, 60, 10.0)
        val out = UnifiedResultOrder.apply(listOf(unknown, slowCheap), 6 * 60, UnifiedResultOrder.Mode.Nearest, keys)
        assertEquals(listOf("A", "Z"), out.map { it.name })
    }

    @Test fun theFilterDropsOnlyEarlierDepartures() {
        val early = Row("E", 5 * 60, 100, 50.0)
        val out = UnifiedResultOrder.apply(listOf(early, slowCheap, mid), 7 * 60, UnifiedResultOrder.Mode.Nearest, keys)
        assertEquals(listOf("A", "C"), out.map { it.name })
    }

    @Test fun anUnknownDurationOrFareSortsLastNotFirst() {
        val noDuration = Row("N", 10 * 60, null, 10.0)
        val noFare = Row("P", 11 * 60, 100, null)
        assertEquals(
            listOf("B", "C", "A", "N"),
            UnifiedResultOrder.apply(listOf(noDuration, fastDear, mid, slowCheap), null, UnifiedResultOrder.Mode.Fastest, keys)
                .map { it.name },
        )
        // N is the cheapest at 10, then A at 40; the row with no fare at all (P) is last, never first.
        assertEquals(
            listOf("N", "A", "C", "B", "P"),
            UnifiedResultOrder.apply(listOf(noFare, slowCheap, fastDear, mid, noDuration), null, UnifiedResultOrder.Mode.Cheapest, keys)
                .map { it.name },
        )
    }

    @Test fun tiesBreakOnTheClockThenTheOperator() {
        val sameDurationB = Row("B", 9 * 60, 100, 50.0)
        val sameDurationA = Row("A", 8 * 60, 100, 50.0)
        val out = UnifiedResultOrder.apply(
            listOf(sameDurationB, sameDurationA), null, UnifiedResultOrder.Mode.Fastest, keys,
        )
        assertEquals(listOf("A", "B"), out.map { it.name })
    }

    @Test fun theClockLabelReadsLikeTheBoard() {
        assertEquals("6:00 م", UnifiedResultOrder.clockLabel(18 * 60))
        assertEquals("12:05 ص", UnifiedResultOrder.clockLabel(5))
        assertEquals("12:00 م", UnifiedResultOrder.clockLabel(12 * 60))
        assertEquals("11:59 ص", UnifiedResultOrder.clockLabel(11 * 60 + 59))
    }
}
