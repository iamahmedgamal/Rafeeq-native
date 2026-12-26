package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusTripsResult
import eg.rafeeq.trains.EnrStations
import eg.rafeeq.trains.SourceAttribution
import eg.rafeeq.trains.Train
import eg.rafeeq.trains.TrainClassAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class UnifiedMergeTest {

    private val day = LocalDate.of(2026, 12, 21)
    private val readAt = Instant.parse("2026-12-20T14:00:00Z")

    private val query = UnifiedSearchQuery(
        from = UnifiedPlace("القاهرة"),
        to = UnifiedPlace("الإسكندرية"),
        date = day,
    )

    private val go = BusOperatorIds.GOBUS

    private fun busPlace(
        id: String,
        name: String,
        operator: String = go,
    ) = BusPlace(
        id = id,
        name = name,
        region = null,
        operator = operator,
        sells = true,
        sellsFrom = true,
        sellsTo = true,
    )

    private fun trip(
        id: String = "fixture-trip",
        time: String? = "08:00",
        operator: String = go,
        seats: Int? = 8,
        fare: Double? = 150.0,
        bookedOut: Boolean? = null,
    ) = BusTrip(
        id = id,
        operator = operator,
        departAt = time?.let { "${day}T$it" },
        arriveAt = "${day}T12:00",
        durationMin = null,
        fromName = "القاهرة",
        toName = "الإسكندرية",
        fareEgp = fare,
        seatsLeft = seats,
        bookedOut = bookedOut,
        bookable = true,
    )

    private fun busRow(
        trip: BusTrip,
        boardingId: String = "1",
        alightingId: String = "2",
        bookingUrl: String = "https://example.test/book",
    ): UnifiedDeparture {

        val answer = BusTripsResult.Ok(
            operator = trip.operator,
            trips = listOf(trip),
            readAt = readAt,
            sourceUrl = "https://example.test/api",
            bookUrl = bookingUrl,
        )

        return requireNotNull(
            UnifiedMerge.fromBus(
                trip = trip,
                result = answer,
                from = busPlace(
                    boardingId,
                    "القاهرة",
                    trip.operator,
                ),
                to = busPlace(
                    alightingId,
                    "الإسكندرية",
                    trip.operator,
                ),
                operatorNameAr = "شركة اختبار",
            ),
        )
    }

    private fun rail(
        number: String = "901",
        time: String = "09:00",
        classes: List<TrainClassAvailability> = listOf(
            TrainClassAvailability("AC 1", 5, 200.0),
            TrainClassAvailability("AC 2", 3, 120.0),
        ),
        onSale: Boolean = true,
    ): Train {

        val from =
            EnrStations.ALL.single { it.ar == "القاهره" }

        val to =
            EnrStations.ALL.single { it.ar == "الاسكندريه" }

        return Train(
            number = number,
            typeAr = null,
            from = from,
            to = to,
            date = day,
            departIso = "${day}T$time:00+02:00",
            arriveIso = "${day}T13:00:00+02:00",
            durationMin = 240,
            classes = classes,
            totalSeats = classes.sumOf { it.seatsRemaining },
            onSale = onSale,
            source = SourceAttribution(
                labelAr = "اختبار",
                url = "https://example.test/rail",
                readAt = readAt,
            ),
        )
    }

    @Test
    fun aggregateBookingCountSurvivesWithoutClassRows() {
        val aggregate = rail(classes = emptyList()).copy(totalSeats = 135, aggregateSeats = 135)
        assertEquals(UnifiedSeats.Count(135), UnifiedMerge.railSeats(aggregate))
        assertEquals(UnifiedSeats.Unknown, UnifiedMerge.railSeats(aggregate.copy(onSale = false)))
        assertEquals(UnifiedSeats.CounterZero, UnifiedMerge.railSeats(aggregate.copy(totalSeats = 0, aggregateSeats = 0)))
        assertEquals(UnifiedSeats.SoldOut, UnifiedMerge.railSeats(aggregate.copy(totalSeats = 0, aggregateSeats = 0, aggregateSoldOut = true)))
        assertEquals(UnifiedSeats.Unknown, UnifiedMerge.railSeats(aggregate.copy(aggregateSoldOut = true)))
    }

    @Test
    fun globallySortsTrainsAndBusesByDeparture() {

        val laterBus = busRow(
            trip("late", "11:00"),
        )

        val earlyBus = busRow(
            trip("early", "07:30"),
        )

        val train = UnifiedMerge.fromRail(
            rail(time = "09:00"),
        )

        val result = UnifiedMerge.sortAndDeduplicate(
            listOf(laterBus, train, earlyBus),
        )

        assertEquals(
            listOf(earlyBus.id, train.id, laterBus.id),
            result.map { it.id },
        )
    }

    @Test
    fun unknownDepartureGoesLast() {

        val unknown = busRow(
            trip("unknown", null),
        )

        val late = busRow(
            trip("late", "23:59"),
        )

        val sorted = UnifiedMerge.sortAndDeduplicate(
            listOf(unknown, late),
        )

        assertEquals(late.id, sorted.first().id)
        assertNull(sorted.last().departure)
    }

    @Test
    fun exactDuplicateIsRemoved() {

        val row = busRow(trip())

        val sorted = UnifiedMerge.sortAndDeduplicate(
            listOf(row, row, row),
        )

        assertEquals(1, sorted.size)
    }

    @Test
    fun boardingOptionsAreNotLostForRepeatedTripId() {

        val first = busRow(
            trip = trip(),
            boardingId = "1",
            bookingUrl = "https://example.test/one",
        )

        val second = busRow(
            trip = trip(),
            boardingId = "3",
            bookingUrl = "https://example.test/three",
        )

        val sorted = UnifiedMerge.sortAndDeduplicate(
            listOf(first, second),
        )

        assertEquals(2, sorted.size)

        assertEquals(
            setOf(
                "https://example.test/one",
                "https://example.test/three",
            ),
            sorted.map { it.booking.url }.toSet(),
        )
    }

    @Test
    fun minimumRealRailFareIsPreservedWithClassBreakdown() {

        val row = UnifiedMerge.fromRail(rail())

        assertEquals(120.0, row.fareEgp!!, 0.0)
        assertTrue(row.fareIsStartingPrice)

        assertEquals(2, row.trainClasses.size)

        assertEquals(
            UnifiedSeats.Count(8),
            row.seats,
        )
    }

    @Test
    fun missingRailFareIsNotZero() {

        val train = rail(
            classes = listOf(
                TrainClassAvailability(
                    code = "AC 1",
                    seatsRemaining = 4,
                    fareEgp = null,
                ),
            ),
        )

        val row = UnifiedMerge.fromRail(train)

        assertNull(row.fareEgp)

        assertEquals(
            UnifiedSeats.Count(4),
            row.seats,
        )
    }

    @Test
    fun timetableDoesNotInventFareOrSeats() {

        val train = rail(
            classes = emptyList(),
            onSale = false,
        )

        val row = UnifiedMerge.fromRail(
            train,
            timetableReadAt = readAt,
        )

        assertEquals(
            DepartureOrigin.TIMETABLE,
            row.origin,
        )

        assertNull(row.fareEgp)

        assertEquals(
            UnifiedSeats.Unknown,
            row.seats,
        )

        assertEquals(
            UnifiedBooking.Kind.CHECK_OFFICIAL,
            row.booking.kind,
        )
    }

    @Test
    fun liveRailAnswerWinsOverTimetable() {

        val live = UnifiedMerge.fromRail(rail())

        val timetable = UnifiedMerge.fromRail(
            rail(
                classes = emptyList(),
                onSale = false,
            ),
        )

        val result = UnifiedMerge.sortAndDeduplicate(
            listOf(timetable, live),
        )

        assertEquals(1, result.size)

        assertEquals(
            DepartureOrigin.LIVE,
            result.single().origin,
        )

        assertEquals(
            120.0,
            result.single().fareEgp!!,
            0.0,
        )
    }

    @Test
    fun liveRailStillWinsWhenItArrivesFirst() {

        val live = UnifiedMerge.fromRail(rail())

        val timetable = UnifiedMerge.fromRail(
            rail(
                classes = emptyList(),
                onSale = false,
            ),
        )

        val result = UnifiedMerge.sortAndDeduplicate(
            listOf(live, timetable),
        )

        assertEquals(1, result.size)

        assertEquals(
            DepartureOrigin.LIVE,
            result.single().origin,
        )
    }

    @Test
    fun enrZeroWithoutFlagIsNotSoldOut() {

        val train = rail(
            classes = listOf(
                TrainClassAvailability(
                    code = "AC 1",
                    seatsRemaining = 0,
                    fareEgp = 100.0,
                    soldOutFlag = false,
                ),
            ),
        )

        assertEquals(
            UnifiedSeats.CounterZero,
            UnifiedMerge.railSeats(train),
        )
    }

    @Test
    fun enrExplicitSoldOutFlagIsHonoured() {

        val train = rail(
            classes = listOf(
                TrainClassAvailability(
                    code = "AC 1",
                    seatsRemaining = 0,
                    fareEgp = 100.0,
                    soldOutFlag = true,
                ),
            ),
        )

        assertEquals(
            UnifiedSeats.SoldOut,
            UnifiedMerge.railSeats(train),
        )
    }

    @Test
    fun busZeroMeansSoldOut() {

        val row = busRow(
            trip(seats = 0),
        )

        assertEquals(
            UnifiedSeats.SoldOut,
            row.seats,
        )

        assertEquals(
            UnifiedBooking.Kind.CHECK_OFFICIAL,
            row.booking.kind,
        )
    }

    @Test
    fun missingBusSeatsAndFareStayUnknown() {

        val row = busRow(
            trip(
                seats = null,
                fare = null,
            ),
        )

        assertEquals(
            UnifiedSeats.Unknown,
            row.seats,
        )

        assertNull(row.fareEgp)
        assertNull(row.durationMinutes)
    }

    @Test
    fun superJetAvailabilityDoesNotInventCount() {

        val row = busRow(
            trip(
                operator = BusOperatorIds.SUPERJET,
                seats = null,
                bookedOut = false,
            ),
        )

        assertEquals(
            UnifiedSeats.AvailableWithoutCount,
            row.seats,
        )
    }

    @Test
    fun blueBusBookedOutIsHonouredWithoutCount() {

        val row = busRow(
            trip(
                operator = BusOperatorIds.BLUEBUS,
                seats = null,
                bookedOut = true,
            ),
        )

        assertEquals(
            UnifiedSeats.SoldOut,
            row.seats,
        )
    }

    @Test
    fun snapshotNeverEntersLiveList() {

        val sample = trip().copy(
            originKind = BusTripOrigin.SNAPSHOT,
        )

        val answer = BusTripsResult.Ok(
            operator = go,
            trips = listOf(sample),
            readAt = readAt,
            sourceUrl = "https://example.test/api",
            bookUrl = "https://example.test/book",
        )

        val row = UnifiedMerge.fromBus(
            trip = sample,
            result = answer,
            from = busPlace("1", "القاهرة"),
            to = busPlace("2", "الإسكندرية"),
            operatorNameAr = "اختبار",
        )

        assertNull(row)
    }

    @Test
    fun failureStateDoesNotRemoveOtherOperatorsResults() {

        val bus = busRow(trip())

        val success = UnifiedOperatorResult(
            operatorId = go,
            operatorNameAr = "جو باص",
            status = UnifiedOperatorStatus.RESULTS,
            departures = listOf(bus),
        )

        val failure = UnifiedOperatorResult(
            operatorId = BusOperatorIds.HIGHJET,
            operatorNameAr = "هاي جيت",
            status = UnifiedOperatorStatus.TIMED_OUT,
            issues = listOf(
                UnifiedIssue(
                    UnifiedIssueKind.TIMEOUT,
                    "الشركة ما ردّتش.",
                ),
            ),
        )

        val result = UnifiedMerge.merge(
            query,
            listOf(failure, success),
        )

        assertEquals(1, result.departures.size)
        assertEquals(2, result.operators.size)
        assertTrue(result.hasPartialCoverage)
        assertTrue(result.isComplete)

        assertEquals(
            UnifiedOperatorStatus.TIMED_OUT,
            result.operators.first().status,
        )
    }

    @Test
    fun loadingIsIndependentOfExistingDepartures() {

        val success = UnifiedOperatorResult(
            operatorId = go,
            operatorNameAr = "جو باص",
            status = UnifiedOperatorStatus.RESULTS,
            departures = listOf(busRow(trip())),
        )

        val pending = UnifiedOperatorResult(
            operatorId = UnifiedOperatorIds.ENR,
            operatorNameAr = "السكة الحديد",
        )

        val result = UnifiedMerge.merge(
            query,
            listOf(success, pending),
        )

        assertTrue(result.isLoading)
        assertTrue(result.hasDepartures)
        assertFalse(result.isComplete)
    }

    @Test
    fun nextDayArrivalRetainsActualDate() {

        val overnight = trip(
            time = "23:00",
        ).copy(
            arriveAt = "2026-12-22T03:00",
        )

        val row = busRow(overnight)

        assertEquals(
            LocalDateTime.parse("2026-12-22T03:00"),
            row.arrival,
        )

        assertTrue(
            row.arrival!!.toLocalDate() >
                row.departure!!.toLocalDate(),
        )
    }
}
