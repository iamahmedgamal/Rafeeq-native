package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.trains.Train
import eg.rafeeq.trains.TrainClassAvailability
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * A CITY selection explicitly permits expansion to verified stations
 * in that city. A STOP selection never permits city expansion.
 */
enum class UnifiedPlaceKind {
    CITY,
    STOP,
}

data class UnifiedPlace(
    val name: String,
    val kind: UnifiedPlaceKind = UnifiedPlaceKind.CITY,

    /**
     * Optional, already verified parent city.
     * Never inferred from a substring of a station name.
     */
    val region: String? = null,
)

data class UnifiedSearchQuery(
    val from: UnifiedPlace,
    val to: UnifiedPlace,
    val date: LocalDate,
)

object UnifiedOperatorIds {
    const val ENR = "enr"

    val LIVE = listOf(
        ENR,
        BusOperatorIds.GOBUS,
        BusOperatorIds.HIGHJET,
        BusOperatorIds.SUPERJET,
        BusOperatorIds.BLUEBUS,
    )
}

enum class UnifiedMode {
    TRAIN,
    BUS,
}

enum class DepartureOrigin {
    /**
     * Live commercial answer from an operator.
     * Does not mean the vehicle is being tracked.
     */
    LIVE,

    /**
     * ENR timetable, without a matching live sales answer.
     */
    TIMETABLE,
}

/**
 * A booking action is not a claim that a seat is available.
 * Booking and payment remain on the official operator site.
 */
data class UnifiedBooking(
    val url: String,
    val kind: Kind,
) {
    enum class Kind {
        BOOK,
        CHECK_OFFICIAL,
    }
}

/**
 * Counts are never synthesised from an availability boolean.
 */
sealed interface UnifiedSeats {

    data class Count(
        val remaining: Int,
    ) : UnifiedSeats

    /**
     * The operator explicitly reports availability but sends no count.
     */
    data object AvailableWithoutCount : UnifiedSeats

    /**
     * An explicit sold-out verdict, not an absent result.
     */
    data object SoldOut : UnifiedSeats

    /**
     * ENR returned zero without its own sold-out flag.
     */
    data object CounterZero : UnifiedSeats

    data object Unknown : UnifiedSeats
}

/**
 * Keep the original source object.
 *
 * This preserves ENR class-level fares and seats and the original
 * BusTrip instead of flattening away information the UI may need.
 */
sealed interface UnifiedTripPayload {

    data class Rail(
        val train: Train,
    ) : UnifiedTripPayload

    data class Coach(
        val trip: BusTrip,
        val boardingId: String,
        val alightingId: String,
    ) : UnifiedTripPayload
}

data class UnifiedDeparture(
    val id: String,
    val operatorId: String,
    val operatorNameAr: String,
    val mode: UnifiedMode,

    val fromName: String,
    val toName: String,

    /**
     * Cairo wall-clock times.
     * Null is unknown, not midnight.
     */
    val departure: LocalDateTime?,
    val arrival: LocalDateTime?,

    val durationMinutes: Int?,

    /**
     * Bus: returned trip fare.
     * Train: minimum among the returned class fares.
     */
    val fareEgp: Double?,

    /**
     * True when the displayed fare represents the minimum of
     * multiple source class fares, not a universal fare.
     */
    val fareIsStartingPrice: Boolean,

    val seats: UnifiedSeats,

    val booking: UnifiedBooking,
    val origin: DepartureOrigin,

    val payload: UnifiedTripPayload,

    /**
     * Data-layer provenance only.
     * Do not print this as a source line on the transport screen.
     */
    val readAt: Instant?,
    val sourceUrl: String?,
) {
    val trainClasses: List<TrainClassAvailability>
        get() = (payload as? UnifiedTripPayload.Rail)
            ?.train
            ?.classes
            .orEmpty()
}

/**
 * Distinct failure reasons are intentionally retained.
 * A timeout, an unknown stop, and a valid empty answer are not
 * interchangeable.
 */
enum class UnifiedIssueKind {
    NO_MATCH,
    AMBIGUOUS_MATCH,
    WRONG_DIRECTION,
    UNVERIFIED_REGION,
    SAME_STOP,
    STATION_LIST_UNAVAILABLE,
    NO_RESPONSE,
    TIMEOUT,
    UNREADABLE_RESPONSE,
    ACCESS_RESTRICTED,
    INVALID_REQUEST,
    PARTIAL_COVERAGE,
    TIMETABLE_UNAVAILABLE,
    INVALID_SOURCE_ROW,
    UNEXPECTED_FAILURE,
}

data class UnifiedIssue(
    val kind: UnifiedIssueKind,
    val messageAr: String,
)

enum class UnifiedOperatorStatus {
    LOADING,

    /** At least one departure and no known coverage failure. */
    RESULTS,

    /** Valid response without any usable departure. */
    EMPTY,

    /** No trip query was made because matching was unsafe. */
    UNMATCHED,

    /** Some routes or sources could not be read. */
    PARTIAL,

    /** No usable answer. */
    FAILED,

    /** The engine stopped waiting at its search deadline. */
    TIMED_OUT,
}

data class UnifiedOperatorResult(
    val operatorId: String,
    val operatorNameAr: String,

    val status: UnifiedOperatorStatus =
        UnifiedOperatorStatus.LOADING,

    val departures: List<UnifiedDeparture> = emptyList(),

    val issues: List<UnifiedIssue> = emptyList(),

    /**
     * Number of real station-pair requests completed.
     * Not an invented coverage percentage.
     */
    val completedPairs: Int = 0,
    val expectedPairs: Int = 0,

    /**
     * A valid empty result is not a claim of no service.
     */
    val emptyMessageAr: String? = null,
)

data class UnifiedSearchResult(
    val query: UnifiedSearchQuery,

    /**
     * One globally ordered list, not five operator groups.
     */
    val departures: List<UnifiedDeparture>,

    /**
     * Every operator retains a state even without departures.
     */
    val operators: List<UnifiedOperatorResult>,
) {
    val isLoading: Boolean
        get() = operators.any {
            it.status == UnifiedOperatorStatus.LOADING
        }

    val isComplete: Boolean
        get() = !isLoading

    val hasDepartures: Boolean
        get() = departures.isNotEmpty()

    val hasPartialCoverage: Boolean
        get() = operators.any {
            it.status == UnifiedOperatorStatus.PARTIAL ||
                it.status == UnifiedOperatorStatus.FAILED ||
                it.status == UnifiedOperatorStatus.TIMED_OUT ||
                it.status == UnifiedOperatorStatus.UNMATCHED
        }
}
