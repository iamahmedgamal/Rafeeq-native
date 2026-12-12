package eg.rafeeq.app.transit.bus

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The one list Ahmed asked for: every live company's trips in a single ranked list, sortable, with the company still
 * named on each row so the person knows who they are about to book with.
 *
 * What this file refuses to do, because the screen has spent a year being honest:
 * - It never invents a duration or a fare. A trip the operator did not give a duration for sorts last under the
 *   duration order and the row says unknown; it is not filled from a timetable we do not have.
 * - It never mixes a dated sample into a live list. Companies whose board is a snapshot, unavailable, or has no
 *   matching station stay out of the rows and are named underneath, because a sample ranked beside live prices reads
 *   as a live price.
 * - It never reorders equal rows unstably: every comparator ends on the trip id.
 */
enum class BusSortMode { DEPARTURE, PRICE, DURATION, NEAREST }

/** One row of the merged list: the trip, the company it came from, that company's booking link, and its distance. */
data class MergedTrip(
    val trip: BusTrip,
    val companyNameAr: String,
    val bookUrl: String,
    /** Straight-line km from the person to the departure station, when both ends publish coordinates. */
    val distanceKm: Double? = null,
)

/** A company that contributed no rows, and the honest sentence for why. */
data class MergedAside(val companyNameAr: String, val reasonAr: String)

data class MergedBoard(
    val rows: List<MergedTrip>,
    /** Companies whose live board answered and is inside [rows]. */
    val companiesWithTrips: Int,
    /** Companies that answered but had nothing for this route/day — not "no service". */
    val companiesEmpty: Int,
    /** Rows whose operator published no duration; the duration order puts them last. */
    val unknownDuration: Int,
    /** Rows whose operator published no fare. */
    val unknownPrice: Int,
    val asides: List<MergedAside>,
    /** True when the nearest order was asked for without a position fix, so the order is departure order. */
    val nearestUnavailable: Boolean,
) {
    val isEmpty: Boolean get() = rows.isEmpty()
}

/** Great-circle distance in km, or null when either end is missing. */
fun distanceKm(fromLat: Double?, fromLon: Double?, toLat: Double?, toLon: Double?): Double? {
    if (fromLat == null || fromLon == null || toLat == null || toLon == null) return null
    val r = 6371.0
    val dLat = Math.toRadians(toLat - fromLat)
    val dLon = Math.toRadians(toLon - fromLon)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(fromLat)) * cos(Math.toRadians(toLat)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

/**
 * Flattens the per-company boards into one list.
 *
 * [origin] is the person's position when the app has one; without it the nearest order is not attempted and
 * [MergedBoard.nearestUnavailable] says so rather than silently sorting by something else.
 */
fun mergeBoard(
    groups: List<BusViewModel.OperatorGroup>,
    afterMinutes: Int? = null,
    origin: Pair<Double, Double>? = null,
): MergedBoard {
    val rows = ArrayList<MergedTrip>()
    val asides = ArrayList<MergedAside>()
    var empty = 0
    var withTrips = 0
    for (group in groups) {
        val state = group.state
        when {
            group.noMatch -> asides += MergedAside(
                group.nameAr,
                "${group.nameAr} مفيهاش محطة بالاسم ده في قائمتها، فما اتسألتش عن الخط ده — ده مش معناه إنها مش بتخدمه.",
            )
            state is BusBoardState.Live -> {
                val shown = filterBusTripsByDepartAfter(state.trips, afterMinutes)
                if (shown.isEmpty()) empty++ else withTrips++
                shown.forEach { trip ->
                    rows += MergedTrip(
                        trip = trip,
                        companyNameAr = group.nameAr,
                        bookUrl = state.bookUrl,
                        distanceKm = distanceKm(
                            origin?.first, origin?.second,
                            trip.fromLatitude, trip.fromLongitude,
                        ),
                    )
                }
            }
            state is BusBoardState.Snapshot -> asides += MergedAside(
                group.nameAr,
                "${group.nameAr} ما ردّتش دلوقتي، فالعينة المحفوظة (أسعار يوم " + state.travelDate +
                    ") مش داخلة القائمة المدمجة — عينة جانب أسعار حية بتتقري كسعر حي.",
            )
            state is BusBoardState.Unavailable -> asides += MergedAside(group.nameAr, state.reasonAr)
            state is BusBoardState.Handoff -> asides += MergedAside(group.nameAr, state.reasonAr)
            else -> Unit
        }
    }
    val unique = rows.distinctBy { it.trip.id }
    return MergedBoard(
        rows = unique,
        companiesWithTrips = withTrips,
        companiesEmpty = empty,
        unknownDuration = unique.count { it.trip.durationMin == null },
        unknownPrice = unique.count { it.trip.fareEgp == null },
        asides = asides,
        nearestUnavailable = origin == null,
    )
}

/**
 * The ranked list for one sort order. Unknown values always go last and stay visible in the row; the comparator ends
 * on the trip id so two identical rows never swap places between recompositions.
 */
fun sortMerged(rows: List<MergedTrip>, mode: BusSortMode, nearestUnavailable: Boolean = false): List<MergedTrip> {
    val byDeparture = compareBy<MergedTrip> { it.trip.departAt == null }
        .thenBy { it.trip.departAt ?: "" }
        .thenBy { it.trip.fareEgp == null }
        .thenBy { it.trip.fareEgp ?: Double.MAX_VALUE }
        .thenBy { it.trip.id }
    return when (mode) {
        BusSortMode.DEPARTURE -> rows.sortedWith(byDeparture)
        BusSortMode.PRICE -> rows.sortedWith(
            compareBy<MergedTrip> { it.trip.fareEgp == null }
                .thenBy { it.trip.fareEgp ?: Double.MAX_VALUE }
                .thenBy { it.trip.departAt == null }
                .thenBy { it.trip.departAt ?: "" }
                .thenBy { it.trip.id },
        )
        BusSortMode.DURATION -> rows.sortedWith(
            compareBy<MergedTrip> { it.trip.durationMin == null }
                .thenBy { it.trip.durationMin ?: Int.MAX_VALUE }
                .thenBy { it.trip.departAt == null }
                .thenBy { it.trip.departAt ?: "" }
                .thenBy { it.trip.id },
        )
        // Without a fix there is no distance to rank by, and pretending otherwise would put a row first for no reason.
        BusSortMode.NEAREST -> if (nearestUnavailable) rows.sortedWith(byDeparture) else rows.sortedWith(
            compareBy<MergedTrip> { it.distanceKm == null }
                .thenBy { it.distanceKm ?: Double.MAX_VALUE }
                .thenBy { it.trip.departAt == null }
                .thenBy { it.trip.departAt ?: "" }
                .thenBy { it.trip.id },
        )
    }
}

/** Row label for the sort chips; the order the person sees them in. */
val BUS_SORT_LABELS: List<Pair<BusSortMode, String>> = listOf(
    BusSortMode.DEPARTURE to "وقت القيام",
    BusSortMode.PRICE to "الأرخص",
    BusSortMode.DURATION to "الأسرع",
    BusSortMode.NEAREST to "الأقرب",
)

/** The one-line summary above the list: how many companies answered, and what could not be counted. */
fun mergedSummaryAr(board: MergedBoard): String {
    if (board.isEmpty) return "مفيش رحلات للخط ده في اليوم ده من الشركات اللي ردّت — ده مش معناه إن الخط موقوف."
    val companies = if (board.companiesWithTrips == 1) "شركة واحدة" else "${board.companiesWithTrips} شركات"
    val parts = ArrayList<String>()
    parts += "${board.rows.size} رحلة من $companies"
    if (board.unknownDuration > 0) parts += "${board.unknownDuration} بدون مدة معلنة"
    if (board.unknownPrice > 0) parts += "${board.unknownPrice} بدون سعر معلن"
    return parts.joinToString(" · ")
}
