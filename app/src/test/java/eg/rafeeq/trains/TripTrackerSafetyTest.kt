package eg.rafeeq.trains

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TripTrackerSafetyTest {
    private val now = Instant.parse("2026-12-25T13:40:00Z")
    private val origin = EnrStation("بداية", "Origin", "1", "1", true, 30.00, 31.00)
    private val middle = EnrStation("وسط", "Middle", "2", "2", true, 30.05, 31.00)
    private val end = EnrStation("نهاية", "End", "3", "3", true, 30.10, 31.00)
    private val outside = EnrStation("خارج", "Outside", "4", "4", true, 30.15, 31.00)
    private val train = Train("2000", null, origin, end, LocalDate.of(2026, 12, 25),
        "2026-12-25T14:00:00+02:00", "2026-12-25T15:20:00+02:00",
        80, emptyList(), 0, false, source = SourceAttribution("fixture", null, now))
    private val stops = listOf(
        TrainStop(origin.id, origin, 0, "2026-12-25T11:59:00Z", "2026-12-25T12:00:00Z", 0, 1),
        TrainStop(middle.id, middle, 1, "2026-12-25T12:30:00Z", "2026-12-25T12:32:00Z", 5500, 2),
        TrainStop(end.id, end, 2, "2026-12-25T13:20:00Z", "2026-12-25T13:21:00Z", 5500, 1),
        TrainStop(outside.id, outside, 3, "2026-12-25T14:00:00Z", "2026-12-25T14:01:00Z", 5500, 1),
    )
    private fun fix(station: EnrStation, ageSeconds: Long = 0L, accuracy: Float? = 20f) =
        GpsFix(station.latitude!!, station.longitude!!, now.minusSeconds(ageSeconds), accuracy)

    @Test fun arrivesAtLateDestinationDespitePastTimetable() {
        val state = TrackerState()
        val result = TripTracker.evaluate(train, stops, fix(end), state, now)
        assertEquals(LivePosition.Kind.GPS, result.position.kind)
        assertEquals(end.id, result.events.filterIsInstance<TripUpdate.Arrived>().single().station.stationId)
        val late = result.events.filterIsInstance<TripUpdate.Delayed>().single()
        assertEquals(19, late.delayMin)
        assertEquals(end.id, late.atStation?.stationId)
        assertNull(result.position.etaToNextStopMin)
        assertTrue(TripTracker.evaluate(train, stops, fix(end), state, now).events.isEmpty())
    }

    @Test fun invalidAndStaleFixesNeverAlertOrMutateState() {
        val state = TrackerState()
        val invalid = listOf(fix(end, 91), fix(end, -1), fix(end, accuracy = null),
            fix(end, accuracy = 101f), fix(end, accuracy = Float.NaN), fix(end, accuracy = -1f),
            GpsFix(Double.NaN, 31.0, now, 20f), GpsFix(95.0, 31.0, now, 20f),
            GpsFix(0.0, 0.0, now, 20f))
        for (f in invalid) {
            val result = TripTracker.evaluate(train, stops, f, state, now)
            assertEquals(LivePosition.Kind.SCHEDULE_ESTIMATE, result.position.kind)
            assertTrue(result.events.isEmpty())
            assertNull(result.position.distanceToNextStopMetres)
        }
        assertNull(state.lastArrivedOrder)
    }

    @Test fun missingEndpointsOutsideSegmentAndAmbiguousStationDoNotReportArrival() {
        val missing = TripTracker.evaluate(train, stops.drop(1), fix(end), TrackerState(), now)
        assertTrue(missing.events.isEmpty())
        val extra = TripTracker.evaluate(train, stops, fix(outside), TrackerState(), now)
        assertEquals(LivePosition.Kind.SCHEDULE_ESTIMATE, extra.position.kind)
        assertTrue(extra.events.isEmpty())
        val sameCoordinates = middle.copy(latitude = end.latitude, longitude = end.longitude)
        val ambiguous = stops.map { if (it.stationId == middle.id) it.copy(station = sameCoordinates) else it }
        assertTrue(TripTracker.evaluate(train, ambiguous, fix(end), TrackerState(), now).events.isEmpty())
    }

    @Test fun previousStationCannotBeReannouncedAfterArrival() {
        val state = TrackerState()
        TripTracker.evaluate(train, stops, fix(end), state, now)
        val back = TripTracker.evaluate(train, stops, fix(middle), state, now)
        assertTrue(back.events.isEmpty())
        assertEquals(2, state.lastArrivedOrder)
    }

    @Test fun accuracyRadiusCanMakeArrivalUncertain() {
        val f = GpsFix(end.latitude!! - 0.0022, end.longitude!!, now, 90f)
        val result = TripTracker.evaluate(train, stops, f, TrackerState(), now)
        assertTrue(result.events.filterIsInstance<TripUpdate.Arrived>().isEmpty())
    }

    @Test fun noFixAndHardExpiryUseMonotonicDeadline() {
        assertFalse(TripTracker.sessionExpired(1000, null, 1000 + TripTracker.NO_VALID_FIX_TIMEOUT_MS - 1))
        assertTrue(TripTracker.sessionExpired(1000, null, 1000 + TripTracker.NO_VALID_FIX_TIMEOUT_MS))
        assertFalse(TripTracker.sessionExpired(1000, 10000, 10000 + TripTracker.NO_VALID_FIX_TIMEOUT_MS - 1))
        assertTrue(TripTracker.sessionExpired(1000, 10000, 10000 + TripTracker.NO_VALID_FIX_TIMEOUT_MS))
        val hardEnd = 1000 + TripTracker.MAX_SESSION_MS
        assertTrue(TripTracker.sessionExpired(1000, hardEnd - 1000, hardEnd))
    }

    @Test fun scheduleOnlyHandlesOffsetTimeAndDoesNotInventEta() {
        val before = Instant.parse("2026-12-25T11:58:00Z")
        val result = TripTracker.evaluate(train, stops, fix(origin).copy(at = before, accuracyMetres = 500f), TrackerState(), before)
        assertEquals(LivePosition.Kind.SCHEDULE_ESTIMATE, result.position.kind)
        assertEquals(origin.id, result.position.nextStop?.stationId)
        assertEquals(1, result.position.etaToNextStopMin)
        assertTrue(result.events.isEmpty())
    }
}
