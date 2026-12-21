package eg.rafeeq.trains

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.Locale

class TrainFilterSelectionRegressionTest {
    private fun row(code: String, seats: Int, fare: Double?) = TrainClassAvailability(code, seats, fare)
    private fun train(number: String, vararg classes: TrainClassAvailability): Train {
        val a = EnrStation("القاهرة", "Cairo", "1", "1")
        val b = EnrStation("الإسكندرية", "Alexandria", "2", "2")
        return Train(number = number, typeAr = null, from = a, to = b,
            date = LocalDate.of(2026, 12, 21), departIso = "2026-12-21T08:00:00+02:00",
            arriveIso = "2026-12-21T11:00:00+02:00", durationMin = 180,
            classes = classes.toList(), totalSeats = classes.sumOf { it.seatsRemaining }, onSale = true,
            source = SourceAttribution(labelAr = "fixture", url = null, readAt = Instant.EPOCH))
    }

    @Test fun selectedClassControlsPriceSummaryAndSorting() {
        val a = train("1", row("AC 1", 4, 90.50), row("AC 2", 4, 300.25))
        val b = train("2", row("AC 1", 4, 120.00), row("AC 2", 4, 180.75))
        val c = train("3", row("AC 1", 4, 50.00), row("AC 2", 4, null))
        val board = listOf(a, b, c)
        assertEquals(listOf("3", "1", "2"), sortTrains(board, TrainSort.CHEAPEST).map { it.number })
        assertEquals(listOf("2", "1", "3"), sortTrains(board, TrainSort.CHEAPEST, "AC 2").map { it.number })
        assertEquals(listOf("AC 2"), classesForFilter(a.classes, "AC 2").map { it.code })
        assertEquals(300.25, lowestFareForFilter(a.classes, "AC 2")!!, 0.0)
        assertNull(lowestFareForFilter(c.classes, "AC 2"))
    }

    @Test fun seatsInAnotherClassDoNotPassAvailableOnly() {
        val rows = listOf(row("AC 1", 8, 100.0), row("AC 2", 0, 200.0))
        assertTrue(matchesClassAndAvailability(rows, "", true))
        assertTrue(matchesClassAndAvailability(rows, "AC 2", false))
        assertFalse(matchesClassAndAvailability(rows, "AC 2", true))
        assertFalse(matchesClassAndAvailability(rows, "AC 3", false))
        assertFalse(matchesClassAndAvailability(rows, "AC 1", true, availabilityKnown = false))
        assertTrue(matchesClassAndAvailability(rows, "AC 1", false, availabilityKnown = false))
    }

    @Test fun unknownTimetableRowsCannotPassClassOrAvailabilityFilter() {
        assertTrue(showTimetableRows("", false))
        assertFalse(showTimetableRows("", true))
        assertFalse(showTimetableRows("AC 1", false))
        assertFalse(showTimetableRows("AC 1", true))
    }

    @Test fun westernDigitsUnderArabicPhoneLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("08:05", formatMinutesOfDay(485))
            assertEquals("8:05 ص", TrainClock.of("2026-12-21T08:05:00+02:00"))
            assertEquals("8:05 AM", TrainClock.of("2026-12-21T08:05:00+02:00", english = true))
        } finally { Locale.setDefault(original) }
    }
}
