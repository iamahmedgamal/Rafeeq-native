package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The seat size follows the room the operator's own rows leave, measured against the widths the app runs on.
 *
 * A fixed 48dp seat overlapped its neighbour on a 360dp screen: GoBus steps 40 units between rows and 60 across, so
 * the row pitch is smaller than the column pitch and a seat sized from the column pitch does not fit the row (main,
 * 22 Dec: 41.3dp of room for a 48dp seat at 360, 34.7dp at 320 - a 28% overlap).
 */
class SeatGeometryTest {

    private val colSpan = 240   // the real answer: PosX 60..300
    private val rowStep = 40    // the real answer: PosY steps 40

    @Test fun aSeatAlwaysFitsTheRoomBetweenRows() {
        for (width in listOf(320f, 360f, 412f)) {
            val g = seatGeometry(width, colSpan, rowStep)
            assertTrue(
                "seat ${g.seatDp}dp does not fit a ${g.rowPitchDp}dp row at ${width}dp wide",
                g.seatDp + 4f <= g.rowPitchDp + 0.01f,
            )
            assertTrue("touch target ${g.touchDp}dp is larger than the row pitch at $width", g.touchDp <= g.rowPitchDp + 0.01f)
            assertTrue("seat ${g.seatDp}dp exceeds the 48dp ceiling at $width", g.seatDp <= 48f + 0.01f)
        }
    }

    @Test fun theWidestPhoneGetsTheFullSeat() {
        assertEquals(48f, seatGeometry(412f, colSpan, rowStep).seatDp, 0.5f)
    }

    @Test fun aNarrowPhoneShrinksTheSeatInsteadOfOverlapping() {
        // 320dp wide: the room between rows is about 34.7dp for a 48dp seat, so the seat has to come down with it.
        val narrow = seatGeometry(320f, colSpan, rowStep)
        assertTrue("expected a seat under 40dp at 320, got ${narrow.seatDp}", narrow.seatDp < 40f)
        assertTrue("expected a seat over 30dp at 320, got ${narrow.seatDp}", narrow.seatDp > 30f)
    }

    @Test fun aMapWithNoRowsStillReturnsUsableNumbers() {
        val g = seatGeometry(360f, 0, 0)
        assertTrue(g.seatDp > 0f)
        assertTrue(g.scaleDpPerUnit > 0f)
        assertTrue(g.rowPitchDp > 0f)
    }
}
