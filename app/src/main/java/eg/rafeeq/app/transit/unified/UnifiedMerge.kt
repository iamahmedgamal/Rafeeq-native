package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusTripsResult
import eg.rafeeq.app.transit.bus.availability
import eg.rafeeq.trains.BusAvailability
import eg.rafeeq.trains.CAIRO_ZONE
import eg.rafeeq.trains.ClassAvailability
import eg.rafeeq.trains.EnrEndpoints
import eg.rafeeq.trains.Train
import eg.rafeeq.trains.availability
import eg.rafeeq.trains.displayAr
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime

object UnifiedMerge {

    private fun railTime(value: String): LocalDateTime? =
        runCatching {
            OffsetDateTime.parse(value)
                .atZoneSameInstant(CAIRO_ZONE)
                .toLocalDateTime()
        }.getOrNull()

    private fun busTime(value: String?): LocalDateTime? {
        if (value.isNullOrBlank()) return null

        // BusTrip normally carries local wall-clock time.
        return runCatching {
            LocalDateTime.parse(value)
        }.getOrNull() ?: runCatching {
            OffsetDateTime.parse(value)
                .atZoneSameInstant(CAIRO_ZONE)
                .toLocalDateTime()
        }.getOrNull()
    }

    private fun validFare(value: Double?): Double? =
        value?.takeIf { it.isFinite() && it >= 0.0 }

    fun railSeats(train: Train): UnifiedSeats {
        if (!train.onSale || train.classes.isEmpty()) {
            return UnifiedSeats.Unknown
        }

        if (train.classes.all {
                it.availability() == ClassAvailability.SOLD_OUT
            }
        ) {
            return UnifiedSeats.SoldOut
        }

        if (train.totalSeats > 0) {
            return UnifiedSeats.Count(train.totalSeats)
        }

        if (train.classes.any {
                it.availability() == ClassAvailability.COUNTER_ZERO
            }
        ) {
            return UnifiedSeats.CounterZero
        }

        return UnifiedSeats.Unknown
    }

    fun busSeats(trip: BusTrip): UnifiedSeats =
        when (val answer = trip.availability()) {
            is BusAvailability.Available -> {
                val count = answer.seatsRemaining
                when {
                    count == null ->
                        UnifiedSeats.AvailableWithoutCount

                    count > 0 ->
                        UnifiedSeats.Count(count)

                    else ->
                        UnifiedSeats.Unknown
                }
            }

            BusAvailability.SoldOut ->
                UnifiedSeats.SoldOut

            is BusAvailability.Uncertain ->
                UnifiedSeats.Unknown
        }

    fun fromRail(
        train: Train,
        timetableReadAt: Instant? = null,
    ): UnifiedDeparture {

        val departure = railTime(train.departIso)
        val arrival = railTime(train.arriveIso)

        val fares = if (train.onSale) {
            train.classes.mapNotNull {
                validFare(it.fareEgp)
            }
        } else {
            emptyList()
        }

        val availability = railSeats(train)

        val bookingKind = if (
            train.onSale &&
            availability != UnifiedSeats.SoldOut
        ) {
            UnifiedBooking.Kind.BOOK
        } else {
            UnifiedBooking.Kind.CHECK_OFFICIAL
        }

        return UnifiedDeparture(
            id = listOf(
                UnifiedOperatorIds.ENR,
                train.number,
                train.from.id,
                train.to.id,
                departure?.withSecond(0)?.withNano(0)
                    ?: train.departIso,
            ).joinToString("|"),

            operatorId = UnifiedOperatorIds.ENR,
            operatorNameAr = "السكة الحديد",
            mode = UnifiedMode.TRAIN,

            fromName = train.from.displayAr(),
            toName = train.to.displayAr(),

            departure = departure,
            arrival = arrival,

            durationMinutes = train.durationMin
                .takeIf { it >= 0 },

            fareEgp = fares.minOrNull(),

            fareIsStartingPrice =
                fares.distinct().size > 1 ||
                    (
                        fares.isNotEmpty() &&
                            fares.size < train.classes.size
                    ),

            seats = availability,

            booking = UnifiedBooking(
                url = EnrEndpoints.bookingLink(
                    train.from,
                    train.to,
                    train.date,
                ),
                kind = bookingKind,
            ),

            origin = if (train.onSale) {
                DepartureOrigin.LIVE
            } else {
                DepartureOrigin.TIMETABLE
            },

            payload = UnifiedTripPayload.Rail(train),

            readAt = if (train.onSale) {
                train.source.readAt
            } else {
                timetableReadAt
            },

            sourceUrl = train.source.url,
        )
    }

    fun fromBus(
        trip: BusTrip,
        result: BusTripsResult.Ok,
        from: BusPlace,
        to: BusPlace,
        operatorNameAr: String,
    ): UnifiedDeparture? {

        // Saved samples must never enter the live departure list.
        if (trip.originKind != BusTripOrigin.LIVE) return null

        if (trip.operator != result.operator) return null

        if (
            from.operator != result.operator ||
            to.operator != result.operator
        ) {
            return null
        }

        val departure = busTime(trip.departAt)
        val arrival = busTime(trip.arriveAt)

        val availability = busSeats(trip)

        val bookingKind = if (
            trip.bookable &&
            availability != UnifiedSeats.SoldOut
        ) {
            UnifiedBooking.Kind.BOOK
        } else {
            UnifiedBooking.Kind.CHECK_OFFICIAL
        }

        return UnifiedDeparture(
            id = listOf(
                trip.operator,
                trip.id,
                from.id,
            
    to.id,
                trip.departAt.orEmpty(),
                trip.fromName,
                trip.toName,
                trip.className.orEmpty(),
            ).joinToString("|"),

            operatorId = trip.operator,
            operatorNameAr = operatorNameAr,
            mode = UnifiedMode.BUS,

            fromName = trip.fromName.ifBlank { from.name },
            toName = trip.toName.ifBlank { to.name },

            departure = departure,
            arrival = arrival,

            durationMinutes = trip.durationMin
                ?.takeIf { it >= 0 },

            fareEgp = validFare(trip.fareEgp),
            fareIsStartingPrice = false,

            seats = availability,

            booking = UnifiedBooking(
                url = result.bookUrl,
                kind = bookingKind,
            ),

            origin = DepartureOrigin.LIVE,

            payload = UnifiedTripPayload.Coach(
                trip = trip,
                boardingId = from.id,
                alightingId = to.id,
            ),

            readAt = result.readAt,
            sourceUrl = result.sourceUrl,
        )
    }

    /**
     * A sale row wins over its timetable-only counterpart.
     *
     * Bus rows keep their actual boarding/alighting sector.
     * A repeated trip ID across different station pairs must not
     * accidentally remove the rider's boarding option.
     */
    fun sortAndDeduplicate(
        rows: List<UnifiedDeparture>,
    ): List<UnifiedDeparture> {

        val unique = LinkedHashMap<String, UnifiedDeparture>()

        for (row in rows) {
            val previous = unique[row.id]

            if (
                previous == null ||
                (
                    previous.origin == DepartureOrigin.TIMETABLE &&
                        row.origin == DepartureOrigin.LIVE
                )
            ) {
                unique[row.id] = row
            }
        }

        return unique.values.sortedWith(
            compareBy<UnifiedDeparture> {
                it.departure == null
            }.thenBy {
                it.departure
            }.thenBy {
                it.operatorId
            }.thenBy {
                it.id
            },
        )
    }

    fun merge(
        query: UnifiedSearchQuery,
        operators: List<UnifiedOperatorResult>,
    ): UnifiedSearchResult {

        return UnifiedSearchResult(
            query = query,

            departures = sortAndDeduplicate(
                operators.flatMap { it.departures },
            ),

            operators = operators,
        )
    }
}
