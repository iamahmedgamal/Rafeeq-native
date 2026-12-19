package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A snapshot row's departure time: the row's own "HH:MM" on its own travel date, and nothing at all when the row
 * publishes no time or the time is not a real clock time. The card must be able to say "not stated" rather than
 * show a made-up time, so every failure path here is null, never a placeholder.
 */
class SnapshotDepartAtTest {

    @Test fun aPublishedTimeBecomesTheTripTimeOnTheRowsOwnDate() {
        assertEquals("2026-12-20T07:00", snapshotDepartAt("07:00", "2026-12-20"))
    }

    @Test fun itIsTheShapeTheCardReads() {
        val trip = BusTrip(
            id = "snapshot:row", operator = BusOperatorIds.GOBUS,
            departAt = snapshotDepartAt("23:45", "2026-12-20"),
            fromName = "القاهرة", toName = "الغردقة",
            bookable = false,
        )
        assertEquals("23:45", trip.departHhMm())
    }

    @Test fun aRowWithNoTimeKeepsNoTime() {
        assertNull(snapshotDepartAt(null, "2026-12-20"))
        assertNull(snapshotDepartAt("", "2026-12-20"))
        assertNull(snapshotDepartAt("   ", "2026-12-20"))
    }

    @Test fun aTimeThatIsNotAClockTimeIsNotUsed() {
        assertNull(snapshotDepartAt("25:00", "2026-12-20"))
        assertNull(snapshotDepartAt("7:5", "2026-12-20"))
        assertNull(snapshotDepartAt("07:60", "2026-12-20"))
        assertNull(snapshotDepartAt("2026-12-20T07:00", "2026-12-20"))
    }

    @Test fun aTravelDateThatIsNotADateIsNotUsed() {
        assertNull(snapshotDepartAt("07:00", ""))
        assertNull(snapshotDepartAt("07:00", null))
        assertNull(snapshotDepartAt("07:00", "2026-02-31"))
    }

    @Test fun theNumberTypeFromTheJsonIsNotATime() {
        assertNull(snapshotDepartAt(700.0, "2026-12-20"))
    }
}
