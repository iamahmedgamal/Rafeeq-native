package eg.rafeeq.app.trains

import eg.rafeeq.trains.BookTarget
import eg.rafeeq.trains.DayBoard
import eg.rafeeq.trains.TrainsUiState
import eg.rafeeq.trains.withCachedSchedule
import eg.rafeeq.trains.trainHasDeparted
import eg.rafeeq.trains.EnrStation
import eg.rafeeq.trains.SourceAttribution
import eg.rafeeq.trains.Train
import eg.rafeeq.trains.TrainClassAvailability
import eg.rafeeq.trains.TrainsDesignLogic
import eg.rafeeq.app.ui.ltr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * The decisions behind the locked trains design (Ahmed, 21 Dec 2026, screens s1–s4), pinned where a wrong answer
 * would reach a person: the fare the card prints, whether a seat count may be shown at all, where the booking
 * button sends someone, which day a chip stands for, and what the filter badge counts.
 */
class TrainsDesignLogicTest {

    private fun station(id: String, ar: String) =
        EnrStation(ar = ar, en = "X", id = id, code = "1")

    private fun train(
        classes: List<TrainClassAvailability>,
        onSale: Boolean = true,
    ) = Train(
        number = "80",
        typeAr = null,
        from = station("1", "القاهرة"),
        to = station("2", "أسوان"),
        date = LocalDate.of(2026, 12, 22),
        departIso = "2026-12-22T09:00:00+02:00",
        arriveIso = "2026-12-23T02:05:00+02:00",
        durationMin = 1025,
        classes = classes,
        totalSeats = classes.sumOf { it.seatsRemaining },
        onSale = onSale,
        source = SourceAttribution("الحجز الرسمي", null, Instant.parse("2026-12-21T10:00:00Z")),
    )

    private fun row(code: String, seats: Int, fare: Double?, label: String? = null) =
        TrainClassAvailability(code = code, seatsRemaining = seats, fareEgp = fare, sourceClassAr = label)

    @Test fun theDayChipsStandForTodayTomorrowAndTheDayAfter() {
        val today = LocalDate.of(2026, 12, 21)
        assertEquals(0, TrainsDesignLogic.dayOffset(today, today))
        assertEquals(1, TrainsDesignLogic.dayOffset(today.plusDays(1), today))
        assertEquals(2, TrainsDesignLogic.dayOffset(today.plusDays(2), today))
        // A date outside the three chips is no chip at all, never "today".
        assertEquals(-1, TrainsDesignLogic.dayOffset(today.plusDays(3), today))
        assertEquals(-1, TrainsDesignLogic.dayOffset(today.minusDays(1), today))
    }

    @Test fun theFilterBadgeCountsFiltersNotChips() {
        assertEquals(0, TrainsDesignLogic.activeFilters(null, null, false))
        assertEquals(1, TrainsDesignLogic.activeFilters(null, null, true))
        assertEquals(1, TrainsDesignLogic.activeFilters(null, 600, false))
        assertEquals(2, TrainsDesignLogic.activeFilters(eg.rafeeq.trains.DAY_PARTS[1], 600, false))
        assertEquals(3, TrainsDesignLogic.activeFilters(eg.rafeeq.trains.DAY_PARTS[1], 600, true))
    }

    @Test fun theCardPrintsTheFareItWasGivenAndNeverAGuess() {
        // One class: the fare itself, no «من».
        assertEquals(ltr("150") + " ج.م", TrainsDesignLogic.priceText(train(listOf(row("AC 3", 148, 150.0))), ""))
        // More than one class: the cheapest is a starting point, so it is prefixed.
        assertEquals("من " + ltr("150") + " ج.م", TrainsDesignLogic.priceText(train(listOf(row("AC 3", 10, 150.0), row("AC 2", 4, 300.0))), ""))
        // No fare in the reply: no number on the card at all.
        assertNull(TrainsDesignLogic.priceText(train(listOf(row("AC 3", 10, null))), ""))
        assertNull(TrainsDesignLogic.priceText(train(emptyList()), ""))
    }

    @Test fun theSeatCountIsShownOnlyWhenTheReplyCountedSeats() {
        assertEquals(ltr("148") + " مقعد متاح", TrainsDesignLogic.seatsText(train(listOf(row("AC 3", 100, 150.0), row("AC 2", 48, 300.0))), ""))
        // A zero counter is explicitly distinguished from sold out and from failed/unknown reads.
        assertEquals("العداد رجع صفر — اتأكد في الحجز", TrainsDesignLogic.seatsText(train(listOf(row("AC 3", 0, 150.0))), ""))
        assertEquals("نفدت المقاعد", TrainsDesignLogic.seatsText(train(listOf(row("AC 3", 0, 150.0).copy(soldOutFlag = true))), ""))
        assertEquals("المقاعد غير مؤكدة — اتأكد وقت الحجز", TrainsDesignLogic.seatsText(train(emptyList()), ""))
        assertEquals("المقاعد غير مؤكدة — اتأكد وقت الحجز", TrainsDesignLogic.seatsText(train(listOf(row("AC 3", 10, 150.0))), "", availabilityKnown = false))
    }

    @Test fun aSleeperGoesToTheOperatorsAppAndEverythingElseToTheRailway() {
        assertEquals(BookTarget.RAILWAY, TrainsDesignLogic.bookTarget(train(listOf(row("AC 3", 10, 150.0)))))
        // The class label is the reply's own, so a sleeper is recognised from the data, never from the train number.
        assertEquals(
            BookTarget.SLEEPER_APP,
            TrainsDesignLogic.bookTarget(train(listOf(row("SLP", 10, 900.0, "نوم")))),
        )
    }

    @Test fun theBookingLinksAreTheOnesTheDesignNames() {
        assertEquals("https://obs.enr.gov.eg/o-city/obs/enr/railway/ar/booktickets", TrainsDesignLogic.RAILWAY_BOOKING)
        assertEquals("com.ernst.app", TrainsDesignLogic.SLEEPER_PACKAGE)
        assertTrue(TrainsDesignLogic.SLEEPER_STORE.contains("com.ernst.app"))
    }

    @Test fun cachedScheduleRetainsTimesButNeverLivePricesOrSeats() {
        val sold = train(listOf(row("AC 3", 10, 150.0)))
        val board = DayBoard(
            sold.from, sold.to, sold.date, listOf(sold), emptyList(), 1,
            Instant.parse("2026-12-21T10:00:00Z"), null,
        )
        val state = TrainsUiState.Failed("cached", null, "official", board).withCachedSchedule()
        assertTrue(state is TrainsUiState.Live)
        val cached = state as TrainsUiState.Live
        assertEquals("cached", cached.cachedNote)
        assertTrue(cached.board.onSale.isEmpty())
        val shown = cached.board.timetableOnly.single()
        assertEquals(sold.departIso, shown.departIso)
        assertEquals(0, shown.totalSeats)
        assertTrue(!shown.onSale && shown.classes.isEmpty())
    }

    @Test fun noCachedRowsStillMeansFailure() {
        val failed = TrainsUiState.Failed("offline", null, "official")
        assertEquals(failed, failed.withCachedSchedule())
    }

    @Test fun departuresExpireAtTheirInstantEvenAfterMidnight() {
        val row = train(emptyList())
        assertTrue(!trainHasDeparted(row, Instant.parse("2026-12-22T06:59:59Z")))
        assertTrue(trainHasDeparted(row, Instant.parse("2026-12-22T07:00:00Z")))
        assertTrue(trainHasDeparted(row, Instant.parse("2026-12-23T00:00:00Z")))
    }

    @Test fun theStationCountIsPrintedOnlyWhenTheStopsAreInHand() {
        assertNull(TrainsDesignLogic.stationsCountText(null))
        assertNull(TrainsDesignLogic.stationsCountText(emptyList()))
    }
}
