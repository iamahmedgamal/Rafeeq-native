package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A zero counter is not a sold-out claim (main, 20 Dec).
 *
 * ENR carries its own `noSeats` flag and it has never been true - 22,369 steps over two days, 3,375 of them with a
 * zero count. So the screen may not turn a zero into «نفدت»: the only thing that prints that word is ENR's flag.
 */
class ClassAvailabilityTest {

    private fun row(seats: Int, soldOut: Boolean = false) =
        TrainClassAvailability(code = "GA 2", seatsRemaining = seats, fareEgp = 65.0, soldOutFlag = soldOut)

    @Test fun seatsAreAvailable() {
        assertEquals(ClassAvailability.AVAILABLE, row(5).availability())
    }

    @Test fun aZeroCounterIsNotSoldOut() {
        assertEquals(ClassAvailability.COUNTER_ZERO, row(0).availability())
        assertEquals("العداد رجع صفر — اتأكد في الحجز", row(0).availability().labelAr())
    }

    @Test fun soldOutOnlyWhenEnrSaysSo() {
        assertEquals(ClassAvailability.SOLD_OUT, row(0, soldOut = true).availability())
        assertEquals("نفدت", row(0, soldOut = true).availability().labelAr())
    }

    @Test fun aWholeTrainIsSoldOutOnlyWhenEveryClassCarriesTheFlag() {
        val flagged = Train(
            number = "981", typeAr = null,
            from = EnrStations.findById("606534187276566625")!!,
            to = EnrStations.findById("606534187276566625")!!,
            date = java.time.LocalDate.of(2026, 12, 21),
            departIso = "2026-12-21T08:00:00.000+02:00", arriveIso = "2026-12-21T10:00:00.000+02:00",
            durationMin = 120,
            classes = listOf(row(0, soldOut = true)),
            totalSeats = 0, onSale = true,
            source = SourceAttribution("الحجز الرسمي — السكة الحديد", null, java.time.Instant.parse("2026-12-20T12:40:00Z")),
        )
        assertEquals(AvailabilityState.SoldOut, flagged.availabilityState())
        val zeroOnly = flagged.copy(classes = listOf(row(0)))
        assertEquals(AvailabilityState.Available(listOf(row(0))), zeroOnly.availabilityState())
    }
}
