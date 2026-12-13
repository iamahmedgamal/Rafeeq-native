package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.liveseats.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Test

/** Card render lines per bus operator, known routes. */
class BusLiveSeatsBoardCardRenderTest {
    private fun trip(operator: String, seats: Int?) = LiveTrip(
        id = "1", operator = operator, fromName = "القاهرة", toName = "الغردقة",
        departAt = "2026-12-13T09:30:00", seatsLeft = seats,
    )
    @Test fun goBusRenders() { assertEquals("متبقي 12 مقعد", seatsLineAr(trip("gobus", 12))) }
    @Test fun highJetRenders() { assertEquals("متبقي 45 مقعد", seatsLineAr(trip("highjet", 45))) }
    @Test fun whiteBusSoldOutRenders() { assertEquals("نفدت المقاعد", seatsLineAr(trip("whitebus", 0))) }
}
