package eg.rafeeq.trains

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate

/**
 * Repository seam. The ViewModel and the workers talk ONLY to this interface —
 * never to [EnrApi] directly — so the data source can be swapped without
 * touching UI or automations.
 *
 * Availability truth (Instinct, 2026-12-09, applied as-is): no live GPS and no
 * GTFS-Realtime on ENR's side either, so there is no vehicle-position feed to
 * swap in — ever. Seats come from the ENR booking API directly, no token, per
 * class per exact sector; 0 = sold out, missing train = Uncertain (never sold
 * out). Intercity-bus availability comes from the company site via their relay
 * — endpoint not yet provided (see [EnrApi.fetchBusAvailability]).
 *
 * Freshness rules (ported from the React tree):
 * - Seat/fare reads are NEVER cached as fresh: every board read is a new network
 *   call at the moment the user asks. The Room copy exists only as the fallback
 *   shown (date-free "نسخة محفوظة" chip) when the network fails.
 * - The timetable IS cached per date (it is the same all day, ~220 KB).
 * - A station the booking engine does not know can never be a from/to: the
 *   repository refuses the call and the UI says so, instead of answering for a
 *   different station.
 */

data class SavedRoute(val from: EnrStation, val to: EnrStation)

data class LastRead(
    val from: EnrStation,
    val to: EnrStation,
    val date: LocalDate,
    val readAt: Instant,
    val timetableReadAt: Instant?,
)

interface TrainsRepository {
    /** Day board for one route + date. Network-first; cached board only on failure. */
    suspend fun dayBoard(from: EnrStation, to: EnrStation, date: LocalDate): TrainsUiState

    /** Same, by station ids (for workers that only stored ids). */
    suspend fun dayBoardByIds(fromId: String, toId: String, date: LocalDate): TrainsUiState

    /** Re-read a saved route for the refresh worker. Returns the fresh state. */
    suspend fun refreshDayBoard(from: EnrStation, to: EnrStation, date: LocalDate): TrainsUiState

    /** Compare a fresh board with the cached one: fare/time/train changes only (never seats). */
    suspend fun diffAgainstPrevious(route: SavedRoute, fresh: DayBoard): List<RouteChange>

    /**
     * Live seat check for one train / segment / date. Never cached, never polled.
     * [SeatAvailability.NotFound] means the train is missing from the answer and
     * is therefore Uncertain — never sold out. Only a [SeatAvailability.Known]
     * answer whose classes all read 0 is sold out.
     */
    suspend fun seatAvailability(
        from: EnrStation, to: EnrStation, trainNumber: String, date: LocalDate,
    ): SeatAvailability

    /**
     * Intercity-bus availability for one trip, from the company site via their
     * relay. BLOCKED until the relay endpoint is supplied: returns
     * [BusAvailability.Uncertain] until then (see [EnrApi.fetchBusAvailability]).
     */
    suspend fun busAvailability(
        operator: String, from: String, to: String, date: LocalDate, tripId: String?,
    ): BusAvailability

    /** Stop list for one train, matched from the day timetable (unique match only). */
    suspend fun trainStops(train: Train): List<TrainStop>?

    /** The user's saved / favourite routes (drives the refresh worker + reminders). */
    fun savedRoutes(): Flow<List<SavedRoute>>

    suspend fun saveRoute(route: SavedRoute)
    suspend fun removeRoute(route: SavedRoute)

    /** Fare bands (dashboard-published, Room-cached). Null = not available, never invented. */
    suspend fun fareBandSet(network: String): FareBandSet?
    suspend fun refreshFareBands()

    /** Last week's trips + spending, from the on-device trip/expense log (weekly summary). */
    suspend fun lastWeekTripSummary(): WeekTripSummary

    /**
     * Log a trip the user followed, so the on-device trip log (and the weekly
     * summary that reads it) has something in it. Called when the user follows
     * a trip ([TrainsViewModel.followTrip]) and again when GPS tracking
     * confirms the rider arrived at the alighting station
     * ([TrainTrackingService]): the log upserts by label (route + train number
     * + date), so the second call refreshes the entry instead of counting the
     * trip twice. The label is also what the weekly summary groups by to find
     * the most-used route. Cost is the cheapest class fare ENR returned for
     * this train, or 0.0 when ENR returned no fare (0.0 = fare unknown, not
     * free — the summary only ever sums fares that were actually read).
     */
    suspend fun logTrip(train: Train)

    /** The trip the user chose to follow (tracking service reads it; ViewModel sets it). */
    fun followedTrip(): SavedRoute?
    suspend fun setFollowedTrip(route: SavedRoute?)

    // ── Provenance for the Sources tab (never rendered on trains screens) ────
    suspend fun lastDayBoardRead(): LastRead?
    suspend fun lastStationListRead(): Instant?
}

class EnrTrainsRepository(
    private val api: EnrApi,
    private val db: TrainsDatabase,
    private val serialiser: TrainsCacheSerialiser,
    private val fareBands: FareBandProvider,
    private val tripLog: TripLogStore,
    private val routeStore: SavedTrainRoutesStore,
) : TrainsRepository {

    private val savedRoutesFlow = MutableStateFlow(routeStore.readSaved())
    @Volatile private var lastRead: LastRead? = null

    override fun followedTrip(): SavedRoute? = routeStore.readFollowed()

    override suspend fun setFollowedTrip(route: SavedRoute?) {
        routeStore.setFollowed(route)
    }

    override fun savedRoutes(): Flow<List<SavedRoute>> = synchronized(routeStore) {
        // SessionWipe clears the shared store on sign-out; do not return old routes retained in the graph singleton.
        savedRoutesFlow.value = routeStore.readSaved()
        savedRoutesFlow
    }
    @Volatile private var lastStationRead: Instant? = null
    // In-memory timetable, one per date (React keeps it per session the same way).
    private val timetableJobs = mutableMapOf<LocalDate, TimetableResult>()
    // Pre-refresh board snapshots for change diffing (see refreshDayBoard()).
    private val preRefreshSnapshot = mutableMapOf<String, DayBoard>()

    override suspend fun saveRoute(route: SavedRoute) {
        synchronized(routeStore) { savedRoutesFlow.value = routeStore.add(route) }
    }

    override suspend fun removeRoute(route: SavedRoute) {
        synchronized(routeStore) { savedRoutesFlow.value = routeStore.remove(route) }
    }

    override suspend fun dayBoard(from: EnrStation, to: EnrStation, date: LocalDate): TrainsUiState {
        if (from.id == to.id) {
            return TrainsUiState.Failed(
                messageAr = "المحطة اللي بتركب منها هي نفسها اللي بتنزل فيها، فمفيش رحلة نسأل عنها.",
                readAt = null,
                bookingUrl = EnrEndpoints.BOOKING_PAGE,
            )
        }
        val today = LocalDate.now(CAIRO_ZONE)
        if (date < today) {
            return TrainsUiState.Failed(
                messageAr = "اختار النهارده أو يوم بعده.",
                readAt = null,
                bookingUrl = EnrEndpoints.bookingLink(from, to, today),
            )
        }
        val boardResult = api.fetchDayBoard(from, to, date)
        val timetable = timetableFor(date)
        return combineBoard(from, to, date, boardResult, timetable, allowCacheFallback = true)
    }

    override suspend fun dayBoardByIds(fromId: String, toId: String, date: LocalDate): TrainsUiState {
        val from = EnrStations.findById(fromId) ?: return TrainsUiState.Failed(
            messageAr = "المحطة دي مش من المحطات المربوطة بالحجز الرسمي، فمش بنقدر نسأل عن قطاراتها.",
            readAt = null, bookingUrl = EnrEndpoints.BOOKING_PAGE,
        )
        val to = EnrStations.findById(toId) ?: return TrainsUiState.Failed(
            messageAr = "المحطة دي مش من المحطات المربوطة بالحجز الرسمي، فمش بنقدر نسأل عن قطاراتها.",
            readAt = null, bookingUrl = EnrEndpoints.BOOKING_PAGE,
        )
        return dayBoard(from, to, date)
    }

    override suspend fun refreshDayBoard(from: EnrStation, to: EnrStation, date: LocalDate): TrainsUiState {
        // Refresh worker path: same read, but a failure is silent (no cached fallback
        // shown by a worker — the user is not looking; retry tomorrow instead).
        // Snapshot the cached board BEFORE the fetch: combineBoard() overwrites the
        // cache, so diffAgainstPrevious() would otherwise compare fresh vs. fresh.
        val key = "${from.id}|${to.id}|$date"
        cachedBoard(from, to, date)?.let { preRefreshSnapshot[key] = it }
        val boardResult = api.fetchDayBoard(from, to, date)
        val timetable = timetableFor(date)
        return combineBoard(from, to, date, boardResult, timetable, allowCacheFallback = false)
    }

    /**
     * Merge the booking answer (trains on sale) with the timetable (the whole day).
     * The booking answer stops listing a train once it is no longer on sale — on
     * the day itself that can be a third of the day — so the timetable rows are
     * what make the list "the day" instead of "what is on sale right now".
     * No price is ever borrowed for a timetable-only train.
     */
    private suspend fun combineBoard(
        from: EnrStation, to: EnrStation, date: LocalDate,
        boardResult: DayResult, timetable: TimetableResult,
        allowCacheFallback: Boolean,
    ): TrainsUiState {
        val bookingUrl = EnrEndpoints.bookingLink(from, to, date)
        val timetableTrips = (timetable as? TimetableResult.Ok)?.trips.orEmpty()
        val timetableRows = timetableRouteTrips(timetableTrips, from.id, to.id)
            .filter { it.date == date }
        val timetableReadAt = (timetable as? TimetableResult.Ok)?.readAt

        when (boardResult) {
            is DayResult.Ok -> {
                val sold = boardResult.trains
                val soldKeys = sold.map { "${it.number}|${cairoStamp(it.departIso)}" }.toSet()
                val onlyTimetable = timetableRows.filter {
                    "${it.number}|${cairoStamp(it.departIso)}" !in soldKeys
                }
                val board = DayBoard(
                    from = from, to = to, date = date,
                    onSale = sold, timetableOnly = onlyTimetable,
                    skippedUnreconciled = boardResult.skipped,
                    readAt = boardResult.readAt, timetableReadAt = timetableReadAt,
                )
                cacheBoard(board)
                lastRead = LastRead(from, to, date, boardResult.readAt, timetableReadAt)
                return TrainsUiState.Live(board)
            }
            is DayResult.Empty -> {
                // Empty is NOT "no trains": the railway leaves dates it is not selling
                // yet empty, and today once the last departure has gone.
                if (timetableRows.isNotEmpty()) {
                    val board = DayBoard(
                        from = from, to = to, date = date,
                        onSale = emptyList(), timetableOnly = timetableRows,
                        skippedUnreconciled = 0,
                        readAt = boardResult.readAt, timetableReadAt = timetableReadAt,
                    )
                    // Timetable-only is still a useful last-known schedule when booking data is unavailable.
                    cacheBoard(board)
                    lastRead = LastRead(from, to, date, boardResult.readAt, timetableReadAt)
                    return TrainsUiState.Live(board)
                }
                return TrainsUiState.Empty(
                    messageAr = "الموقع الرسمي مارجّعش قطارات للخط والتاريخ ده. ده مش معناه إن مفيش قطارات ولا إن التذاكر نفدت: الموقع بيسيب التواريخ اللي لسه مش بيبيعها فاضية، وكذلك الأيام اللي قطاراتها قامت. جرّب يوم قريب أو راجع الحجز الرسمي.",
                    readAt = boardResult.readAt, bookingUrl = bookingUrl,
                )
            }
            is DayResult.Unlinked -> return TrainsUiState.Failed(
                messageAr = "المحطة دي مش من المحطات المربوطة بالحجز الرسمي، فمش بنقدر نسأل عن قطاراتها.",
                readAt = boardResult.readAt, bookingUrl = bookingUrl,
            )
            is DayResult.Invalid -> return TrainsUiState.Failed(
                messageAr = "الاختيارات دي مش بتكوّن رحلة نسأل عنها. اختار محطتين مختلفتين ويوم النهارده أو بعده.",
                readAt = boardResult.readAt, bookingUrl = bookingUrl,
            )
            is DayResult.Error -> {
                if (!allowCacheFallback) {
                    return TrainsUiState.Failed(
                        messageAr = "معرفناش نقرا قطارات اليوم ده من الحجز الرسمي. جرّب تاني بعد شوية.",
                        readAt = boardResult.readAt, bookingUrl = bookingUrl,
                    )
                }
                val cached = cachedBoard(from, to, date)?.takeIf { it.onSale.isNotEmpty() || it.timetableOnly.isNotEmpty() }
                    ?: timetableRows.takeIf { it.isNotEmpty() }?.let { rows ->
                        DayBoard(from, to, date, emptyList(), rows, 0, timetableReadAt ?: boardResult.readAt, timetableReadAt)
                    }
                return if (cached != null) {
                    TrainsUiState.Failed(
                        messageAr = "معرفناش نقرا قطارات اليوم ده من الحجز الرسمي، فدي النسخة المحفوظة.",
                        readAt = boardResult.readAt, bookingUrl = bookingUrl, cachedBoard = cached,
                    )
                } else {
                    TrainsUiState.Failed(
                        messageAr = "معرفناش نقرا قطارات اليوم ده من الحجز الرسمي، أو الرد جه بشكل مش متوقع. مفيش رقم بنعرضه.",
                        readAt = boardResult.readAt, bookingUrl = bookingUrl,
                    )
                }
            }
        }
    }

    private suspend fun timetableFor(date: LocalDate): TimetableResult {
        timetableJobs[date]?.let { return it }
        // Room first: the timetable is the same all day.
        db.timetableDao().get(date.toString())?.let { cached ->
            val trips = serialiser.deserialiseTimetable(cached.payloadJson)
            if (trips.isNotEmpty()) {
                val ok = TimetableResult.Ok(trips, Instant.ofEpochMilli(cached.readAtEpochMs))
                timetableJobs[date] = ok
                return ok
            }
        }
        val fresh = api.fetchTimetable(date)
        if (fresh is TimetableResult.Ok) {
            db.timetableDao().put(
                CachedTimetable(date.toString(), serialiser.serialiseTimetable(fresh.trips), fresh.readAt.toEpochMilli()),
            )
            timetableJobs[date] = fresh
        }
        return fresh
    }

    private suspend fun cacheBoard(board: DayBoard) {
        val key = "${board.from.id}|${board.to.id}|${board.date}"
        db.dayBoardDao().put(
            CachedDayBoard(
                key = key, fromId = board.from.id, toId = board.to.id, date = board.date.toString(),
                payloadJson = serialiser.serialiseDayBoard(board),
                readAtEpochMs = board.readAt.toEpochMilli(),
                timetableReadAtEpochMs = board.timetableReadAt?.toEpochMilli(),
            ),
        )
    }

    private suspend fun cachedBoard(from: EnrStation, to: EnrStation, date: LocalDate): DayBoard? {
        val key = "${from.id}|${to.id}|$date"
        val row = db.dayBoardDao().get(key) ?: return null
        return serialiser.deserialiseDayBoard(row.payloadJson)
    }

    override suspend fun diffAgainstPrevious(route: SavedRoute, fresh: DayBoard): List<RouteChange> {
        // Diffed against the pre-refresh snapshot taken in refreshDayBoard().
        // No snapshot (first-ever read) = no baseline = no alert, never a false one.
        val key = "${route.from.id}|${route.to.id}|${fresh.date}"
        val previous = preRefreshSnapshot.remove(key) ?: return emptyList()
        return diffBoards(previous, fresh)
    }

    override suspend fun seatAvailability(
        from: EnrStation, to: EnrStation, trainNumber: String, date: LocalDate,
    ): SeatAvailability = api.fetchSeats(from, to, trainNumber, date)

    override suspend fun busAvailability(
        operator: String, from: String, to: String, date: LocalDate, tripId: String?,
    ): BusAvailability = api.fetchBusAvailability(operator, from, to, date, tripId)

    override suspend fun trainStops(train: Train): List<TrainStop>? {
        val timetable = timetableFor(train.date)
        val trips = (timetable as? TimetableResult.Ok)?.trips ?: return null
        return matchTripStops(trips, train, train.from.id, train.to.id)
    }

    override suspend fun fareBandSet(network: String): FareBandSet? = fareBands.cachedBandSet(network)

    override suspend fun refreshFareBands() = fareBands.refreshAll()

    override suspend fun lastWeekTripSummary(): WeekTripSummary = tripLog.lastWeekSummary()

    override suspend fun logTrip(train: Train) {
        val label = "${train.from.displayAr()} ← ${train.to.displayAr()} · قطار ${train.number} · ${train.date}"
        val fare = train.classes.mapNotNull { it.fareEgp }.minOrNull() ?: 0.0
        tripLog.logTrip(label, fare)
    }

    override suspend fun lastDayBoardRead(): LastRead? = lastRead

    override suspend fun lastStationListRead(): Instant? = lastStationRead
}

/** Pure diff: fare / time / train-list changes only. Seat counts are never diffed. */
fun diffBoards(previous: DayBoard, fresh: DayBoard): List<RouteChange> {
    val changes = mutableListOf<RouteChange>()
    val prevByNo = previous.onSale.associateBy { "${it.number}|${cairoStamp(it.departIso)}" }
    val freshByNo = fresh.onSale.associateBy { "${it.number}|${cairoStamp(it.departIso)}" }
    for ((key, train) in freshByNo) {
        val prev = prevByNo[key]
        if (prev == null) {
            changes += RouteChange(RouteChange.Kind.TRAIN_ADDED, train.number, "قطار ${train.number} بقى معروض للبيع")
            continue
        }
        val prevFare = prev.classes.minOfOrNull { it.fareEgp ?: Double.MAX_VALUE }
        val freshFare = train.classes.minOfOrNull { it.fareEgp ?: Double.MAX_VALUE }
        if (prevFare != null && freshFare != null && prevFare != Double.MAX_VALUE &&
            freshFare != Double.MAX_VALUE && prevFare != freshFare
        ) {
            changes += RouteChange(
                RouteChange.Kind.FARE_CHANGED, train.number,
                "سعر قطار ${train.number} بقى ${freshFare.toInt()} ج بدل ${prevFare.toInt()} ج",
            )
        }
    }
    for ((key, train) in prevByNo) {
        if (key !in freshByNo) {
            // "No longer listed" is NOT "sold out": a train missing from the
            // fresh answer is Uncertain — it may be off sale, not yet on sale,
            // or unreadable. Never report it as sold out.
            changes += RouteChange(RouteChange.Kind.TRAIN_REMOVED, train.number, "قطار ${train.number} مبقاش معروض للبيع")
        }
    }
    return changes
}

/** On-device trip + expense log (the React tree keeps this in localStorage; native keeps it in the app's local key/value store — see [SharedPrefsTripLogStore], not Room: a cache-table bump + migration for one small user log would be the wrong trade). */
interface TripLogStore {
    suspend fun lastWeekSummary(): WeekTripSummary
    suspend fun logTrip(labelAr: String, costEgp: Double)
}
