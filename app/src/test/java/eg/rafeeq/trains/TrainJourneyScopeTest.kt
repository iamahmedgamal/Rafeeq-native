package eg.rafeeq.trains

import org.junit.Assert.*
import org.junit.Test

class TrainJourneyScopeTest {
    @Test fun sameTrainAndDepartureCannotShareDifferentSegmentsOrDates() {
        val depart = "2026-12-27T04:35:00+02:00"
        val a = trainJourneyKey("Cairo", "Alex", "2026-12-27", "2007", depart)
        val b = trainJourneyKey("Cairo", "Giza", "2026-12-27", "2007", depart)
        val c = trainJourneyKey("Alex", "Cairo", "2026-12-27", "2007", depart)
        val d = trainJourneyKey("Cairo", "Alex", "2026-12-28", "2007", depart)
        assertEquals(4, setOf(a,b,c,d).size)
        assertEquals(a, trainJourneyKey("Cairo", "Alex", "2026-12-27", "2007", depart))
    }
    @Test fun newSearchClearsLateBoardSeatsAndStops() {
        val g = TrainJourneyReadGuard()
        val oldBoard = g.invalidate()
        val oldSeat = g.snapshot()
        val oldStops = g.snapshot()
        val newBoard = g.invalidate()
        assertFalse(g.accepts(oldBoard))
        assertFalse(g.accepts(oldSeat))
        assertFalse(g.accepts(oldStops))
        assertTrue(g.accepts(newBoard))
        g.invalidate()
        assertFalse(g.accepts(newBoard))
    }
}
