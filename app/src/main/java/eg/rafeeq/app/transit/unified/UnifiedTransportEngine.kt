package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusApi
import eg.rafeeq.app.transit.bus.BusError
import eg.rafeeq.app.transit.bus.BusOperatorProvider
import eg.rafeeq.app.transit.bus.BusOperators
import eg.rafeeq.app.transit.bus.BusPlacesResult
import eg.rafeeq.app.transit.bus.BusTripOrigin
import eg.rafeeq.app.transit.bus.BusTripsResult
import eg.rafeeq.trains.CAIRO_ZONE
import eg.rafeeq.trains.DayResult
import eg.rafeeq.trains.EnrApi
import eg.rafeeq.trains.TimetableResult
import eg.rafeeq.trains.timetableRouteTrips
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.time.LocalDate
import kotlinx.coroutines.ensureActive

/**
 * Unified live search over the existing ENR API and bus providers.
 *
 * No UI dependencies.
 * No new network stack.
 * No paid service.
 * No periodic refresh.
 *
 * Own this object for the lifetime of the consuming ViewModel or
 * application service and call close() when that owner is destroyed.
 */
class UnifiedTransportEngine(
    private val enrApi: EnrApi = EnrApi(),
    private val busApi: BusApi = BusApi(),

    private val busProviders: List<BusOperatorProvider> =
        BusOperators.live(),

    /**
     * Search policy, not operator data.
     *
     * The supplied ENR client permits a 45-second read and a
     * 10-second connection. It must not delay other operators.
     */
    private val searchTimeoutMs: Long = 55_000L,

    /**
     * Bound concurrent station-pair requests without silently
     * truncating the list of matched station pairs.
     */
    private val maxParallelBusPairs: Int = 3,
    private val maxParallelRailPairs: Int = 2,
) : Closeable {

    private val workers =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)


    init {
        require(searchTimeoutMs > 0)
        require(maxParallelBusPairs > 0)
        require(maxParallelRailPairs > 0)

        require(
            busProviders.map { it.descriptor.id }
                .distinct().size == busProviders.size,
        ) {
            "Duplicate bus operator IDs"
        }
    }

    override fun close() {
        workers.cancel()
    }

    /**
     * Convenience entry point for city-to-city searches.
     */
    fun search(
        from: String,
        to: String,
        date: LocalDate,
    ): Flow<UnifiedSearchResult> =
        search(
            UnifiedPlace(from),
            UnifiedPlace(to),
            date,
        )

    /**
     * Use this overload when a picker has explicitly selected
     * a particular stop rather than a whole city.
     */
    fun search(
        from: UnifiedPlace,
        to: UnifiedPlace,
        date: LocalDate,
    ): Flow<UnifiedSearchResult> = flow {

        check(workers.isActive) {
            "UnifiedTransportEngine is closed"
        }

        val query = UnifiedSearchQuery(from, to, date)

        val states =
            LinkedHashMap<String, UnifiedOperatorResult>()

        states[UnifiedOperatorIds.ENR] =
            UnifiedOperatorResult(
                operatorId = UnifiedOperatorIds.ENR,
                operatorNameAr = "السكة الحديد",
            )

        for (provider in busProviders) {
            val descriptor = provider.descriptor

            states[descriptor.id] =
                UnifiedOperatorResult(
                    operatorId = descriptor.id,
                    operatorNameAr = descriptor.nameAr,
                )
        }

        fun current(): UnifiedSearchResult =
            UnifiedMerge.merge(
                query,
                states.values.toList(),
            )

        val invalid = validate(query)

        if (invalid != null) {
            states.keys.toList().forEach { id ->
                states[id] = states.getValue(id).copy(
                    status = UnifiedOperatorStatus.FAILED,
                    issues = listOf(invalid),
                )
            }

            emit(current())
            return@flow
        }

        // Publish all loading states before any company responds.
        emit(current())

        val events =
            Channel<UnifiedOperatorResult>(Channel.UNLIMITED)

        /*
         * Only this search's channel accepts these events.
         * A cancelled or superseded search cannot mutate another one.
         */
        fun publish(result: UnifiedOperatorResult) {
            events.trySend(result)
        }

        val jobs = mutableListOf<kotlinx.coroutines.Job>()

        fun start(
            initial: UnifiedOperatorResult,
            block: suspend () -> Unit,
        ) {
            jobs += workers.launch {
                try {
                    block()
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    publish(
                        initial.copy(
                            status = UnifiedOperatorStatus.FAILED,
                            issues = listOf(
                                UnifiedIssue(
                                    UnifiedIssueKind.UNEXPECTED_FAILURE,
                                    "معرفناش نقرا الرحلات دلوقتي. جرّب تاني.",
                                ),
                            ),
                        ),
                    )
                }
            }
        }

        // Permits belong to THIS search (review, 22 Dec): they were engine fields, so a search the user abandoned
        // kept its permits while a blocking read finished - HttpURLConnection keeps going after cancellation, up to
        // the read timeout - and the next search queued behind a dead one until its own deadline. Per search, a
        // stale one cannot starve a new one.
        val busPermits = Semaphore(maxParallelBusPairs)
        val railPermits = Semaphore(maxParallelRailPairs)

        try {
            val railInitial =
                states.getValue(UnifiedOperatorIds.ENR)

            start(railInitial) {
                readRail(query, railInitial, ::publish, railPermits)
            }

            busProviders.forEach { provider ->
                val initial =
                    states.getValue(provider.descriptor.id)

                start(initial) {
                    readBus(
                        provider,
                        query,
                        initial,
                        ::publish,
                        busPermits,
                    )
                }
            }

            /*
             * A monotonic deadline, independent of clock changes.
             *
             * The event consumer never joins the underlying blocking
             * network reads when the deadline expires.
             */
            val startedAt = System.nanoTime()

            while (
                states.values.any {
                    it.status == UnifiedOperatorStatus.LOADING
                }
            ) {
                val elapsedMs =
                    (System.nanoTime() - startedAt) / 1_000_000L

                val remainingMs = searchTimeoutMs - elapsedMs

                if (remainingMs <= 0L) break

                val next = withTimeoutOrNull(remainingMs) {
                    events.receive()
                } ?: break

                val previous = states[next.operatorId]
                    ?: continue

                if (
                    previous.status !=
                    UnifiedOperatorStatus.LOADING
                ) {
                    continue
                }

                /*
                 * An unexpected failure must not erase rows that
                 * were already received for this operator.
                 */
                states[next.operatorId] = if (
                    next.status == UnifiedOperatorStatus.FAILED &&
                    previous.departures.isNotEmpty()
                ) {
                    previous.copy(
                        status = UnifiedOperatorStatus.PARTIAL,
                        issues = previous.issues + next.issues,
                    )
                } else {
                    next
                }

                emit(current())
            }

            /*
             * Whatever was already buffered when the deadline hit is still an answer (review, 22 Dec): the loop
             * broke on remainingMs <= 0 and left events sitting in the UNLIMITED channel, so an operator that had
             * finished in time was marked TIMED_OUT below. Drain the channel before anyone is marked.
             */
            while (true) {
                val next = events.tryReceive().getOrNull() ?: break

                val previous = states[next.operatorId] ?: continue

                if (previous.status != UnifiedOperatorStatus.LOADING) continue

                states[next.operatorId] = if (
                    next.status == UnifiedOperatorStatus.FAILED &&
                    previous.departures.isNotEmpty()
                ) {
                    previous.copy(
                        status = UnifiedOperatorStatus.PARTIAL,
                        issues = previous.issues + next.issues,
                    )
                } else {
                    next
                }

                emit(current())
            }

            var changed = false

            for ((id, result) in states.toMap()) {
                if (
                    result.status !=
                    UnifiedOperatorStatus.LOADING
                ) {
                    continue
                }

                changed = true

                states[id] = result.copy(
                    status = if (result.departures.isEmpty()) {
                        UnifiedOperatorStatus.TIMED_OUT
                    } else {
                        UnifiedOperatorStatus.PARTIAL
                    },

                    issues = result.issues + UnifiedIssue(
                        UnifiedIssueKind.TIMEOUT,
                        if (result.departures.isEmpty()) {
                            "الشركة ما ردّتش في الوقت المتاح. جرّب تاني."
                        } else {
                            "وصل جزء من الرحلات، وباقي الطلبات ما ردّتش في الوقت المتاح."
                        },
                    ),
                )
            }

            if (changed) emit(current())

        } finally {
            /*
             * Do not join here: HttpURLConnection may still be in
             * a blocking read, even after coroutine cancellation.
             */
            events.close()
            jobs.forEach { it.cancel() }
        }
    }

    private fun validate(
        query: UnifiedSearchQuery,
    ): UnifiedIssue? {

        if (
            query.from.name.isBlank() ||
            query.to.name.isBlank()
        ) {
            return UnifiedIssue(
                UnifiedIssueKind.INVALID_REQUEST,
                "اختار مكان القيام ومكان الوصول.",
            )
        }

        if (
            eg.rafeeq.app.transit.bus.normaliseBusPlaceName(
                query.from.name,
            ) ==
            eg.rafeeq.app.transit.bus.normaliseBusPlaceName(
                query.to.name,
            ) &&
            query.from.kind == query.to.kind &&
            query.from.region == query.to.region
        ) {
            return UnifiedIssue(
                UnifiedIssueKind.SAME_STOP,
                "مكان القيام والوصول لازم يكونوا مختلفين.",
            )
        }

        if (query.date.isBefore(LocalDate.now(CAIRO_ZONE))) {
            return UnifiedIssue(
                UnifiedIssueKind.INVALID_REQUEST,
                "اختار النهارده أو يوم بعده.",
            )
        }

        return null
    }

    private suspend fun readBus(
        provider: BusOperatorProvider,
        query: UnifiedSearchQuery,
        initial: UnifiedOperatorResult,
        publish: (UnifiedOperatorResult) -> Unit,
        busPermits: Semaphore,
    ) {
        val operatorId = provider.descriptor.id

        val placesAnswer = provider.places(busApi)

        if (placesAnswer is BusPlacesResult.Failed) {
            val issue = if (
                placesAnswer.error == BusError.Gated
            ) {
                busIssue(placesAnswer.error)
            } else {
                UnifiedIssue(
                    UnifiedIssueKind.STATION_LIST_UNAVAILABLE,
                    "قائمة محطات الشركة ما اتحمّلتش، فمقدرناش نطابق الرحلة.",
                )
            }

            publish(
                initial.copy(
                    status = UnifiedOperatorStatus.FAILED,
                    issues = listOf(issue),
                ),
            )
            return
        }

        val places =
            (placesAnswer as BusPlacesResult.Ok).places

        if (places.isEmpty()) {
            publish(
                initial.copy(
                    status = UnifiedOperatorStatus.FAILED,
                    issues = listOf(
                        UnifiedIssue(
                            UnifiedIssueKind.STATION_LIST_UNAVAILABLE,
                            "الشركة ما رجّعتش قائمة محطات نقدر نبحث فيها.",
                        ),
                    ),
                ),
            )
            return
        }

        val from = UnifiedPlaceMatcher.matchBus(
            wanted = query.from,
            operatorId = operatorId,
            operatorPlaces = places,
            departure = true,
        )

        val to = UnifiedPlaceMatcher.matchBus(
            wanted = query.to,
            operatorId = operatorId,
            operatorPlaces = places,
            departure = false,
        )

        val refusals = listOfNotNull(
            (from as? PlaceMatch.Refused)?.issue,
            (to as? PlaceMatch.Refused)?.issue,
        ).distinct()

        if (refusals.isNotEmpty()) {
            publish(
                initial.copy(
                    status = UnifiedOperatorStatus.UNMATCHED,
                    issues = refusals,
                ),
            )
            return
        }

        val fromPlaces =
            (from as PlaceMatch.Matched).places

        val toPlaces =
            (to as PlaceMatch.Matched).places

        val pairs = fromPlaces.flatMap { f ->
            toPlaces.mapNotNull { t ->
                if (f.id == t.id) null else f to t
            }
        }.distinctBy { (f, t) ->
            f.id to t.id
        }

        if (pairs.isEmpty()) {
            publish(
                sameStation(initial),
            )
            return
        }

        val rows = mutableListOf<UnifiedDeparture>()
        val issues = mutableListOf<UnifiedIssue>()

        var completed = 0
        var successful = 0

        fun progress(
            status: UnifiedOperatorStatus,
        ): UnifiedOperatorResult =
            initial.copy(
                status = status,
                departures =
                    UnifiedMerge.sortAndDeduplicate(rows),
                issues = issues.distinct(),
                completedPairs = completed,
                expectedPairs = pairs.size,

                emptyMessageAr =
                    if (status == UnifiedOperatorStatus.EMPTY) {
                        "الشركة ما رجّعتش رحلات للخط واليوم دول. ده مش معناه إن الخط موقوف."
                    } else {
                        null
                    },
            )

        publish(progress(UnifiedOperatorStatus.LOADING))

        /*
         * One operator processes bounded batches.
         *
         * No take(6): the existing bus board caps station pairs,
         * which could omit valid city departures in this engine.
         */
        for (batch in pairs.chunked(maxParallelBusPairs)) {

            val answers = coroutineScope {
                batch.map { (f, t) ->
                    async {
                        val answer = try {
                            busPermits.withPermit {
                                provider.trips(
                                    busApi,
                                    f,
                                    t,
                                    query.date,
                                )
                            }
                        } catch (cancelled: CancellationException) {
                            // Only OUR cancellation aborts the operator (review, 22 Dec): TimeoutCancellation is a
                            // CancellationException too, so one slow pair rethrown from here killed the whole
                            // operator job and every pair that had already answered was lost. ensureActive() asks
                            // whether this coroutine is really cancelled; if it is not, the pair simply failed.
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            null
                        } catch (_: Exception) {
                            null
                        }

                        Triple(f, t, answer)
                    }
                }.awaitAll()
            }

            for ((f, t, answer) in answers) {
                completed++

                when (answer) {
                    null -> issues += UnifiedIssue(
                        UnifiedIssueKind.NO_RESPONSE,
                        "طلب من طلبات الرحلات ما ردّش.",
                    )

                    is BusTripsResult.Failed -> {
                        issues += busIssue(answer.error)
                    }

                    is BusTripsResult.Ok -> {
                        if (answer.operator != operatorId) {
                            issues += UnifiedIssue(
                                UnifiedIssueKind.UNREADABLE_RESPONSE,
                                "رد الشركة مش مطابق لطلب الرحلة.",
                            )
                            continue
                        }

                        successful++

                        for (trip in answer.trips) {
                            val row = UnifiedMerge.fromBus(
                                trip = trip,
                                result = answer,
                                from = f,
                                to = t,
                                operatorNameAr =
                                    provider.descriptor.nameAr,
                            )

                            if (
                                row == null ||
                                trip.originKind != BusTripOrigin.LIVE ||
                                (
                                    row.departure != null &&
                                        row.departure.toLocalDate() !=
                                        query.date
                                ) ||
                                (
                                    trip.departAt != null &&
                                        row.departure == null
                                )
                            ) {
                                issues += UnifiedIssue(
                                    UnifiedIssueKind.INVALID_SOURCE_ROW,
                                    "في رحلة من رد الشركة مقدرناش نأكد بياناتها.",
                                )
                                continue
                            }

                            rows += row
                        }
                    }
                }
            }

            publish(progress(UnifiedOperatorStatus.LOADING))
        }

        val finalStatus = when {
            successful == 0 ->
                UnifiedOperatorStatus.FAILED

            issues.isNotEmpty() ->
                UnifiedOperatorStatus.PARTIAL

            rows.isEmpty() ->
                UnifiedOperatorStatus.EMPTY

            else ->
                UnifiedOperatorStatus.RESULTS
        }

        publish(progress(finalStatus))
    }

    private suspend fun readRail(
        query: UnifiedSearchQuery,
        initial: UnifiedOperatorResult,
        publish: (UnifiedOperatorResult) -> Unit,
        railPermits: Semaphore,
    ) {
        val from =
            UnifiedPlaceMatcher.matchRail(query.from)

        val to =
            UnifiedPlaceMatcher.matchRail(query.to)

        val refusals = listOfNotNull(
            (from as? PlaceMatch.Refused)?.issue,
            (to as? PlaceMatch.Refused)?.issue,
        ).distinct()

        if (refusals.isNotEmpty()) {
            publish(
                initial.copy(
                    status = UnifiedOperatorStatus.UNMATCHED,
                    issues = refusals,
                ),
            )
            return
        }

        val fromStations =
            (from as PlaceMatch.Matched).places

        val toStations =
            (to as PlaceMatch.Matched).places

        val pairs = fromStations.flatMap { f ->
            toStations.mapNotNull { t ->
                if (f.id == t.id) null else f to t
            }
        }.distinctBy { (f, t) ->
            f.id to t.id
        }

        if (pairs.isEmpty()) {
            publish(sameStation(initial))
            return
        }

        val rows = mutableListOf<UnifiedDeparture>()
        val issues = mutableListOf<UnifiedIssue>()

        var completed = 0
        var successful = 0

        fun progress(
            status: UnifiedOperatorStatus,
        ): UnifiedOperatorResult =
            initial.copy(
                status = status,
                departures =
                    UnifiedMerge.sortAndDeduplicate(rows),
                issues = issues.distinct(),
                completedPairs = completed,
                expectedPairs = pairs.size,

                emptyMessageAr =
                    if (status == UnifiedOperatorStatus.EMPTY) {
                        "الحجز الرسمي ما رجّعش قطارات للخط والتاريخ ده. ده مش معناه إن التذاكر نفدت أو إن مفيش قطارات."
                    } else {
                        null
                    },
            )

        publish(progress(UnifiedOperatorStatus.LOADING))

        coroutineScope {

            /*
             * rows, issues and the counters are written by two coroutines now, so they have one owner at a time.
             */
            val lock = Mutex()

            /*
             * One timetable request for the day, not one per station
             * pair. Sales and timetable reads run independently.
             *
             * The timetable merges the moment it answers (review, 1.1): it used to be awaited only after the whole
             * sales loop, so a timetable that arrived in two seconds sat unused while slow sales ran past the
             * deadline, and the rows were thrown away with a TIMED_OUT verdict. That is exactly the "sales failed,
             * timetable available" case this file says it handles.
             */
            val timetableJob = launch {
                val answer = try {
                    enrApi.fetchTimetable(query.date)
                } catch (cancelled: CancellationException) {
                    // Same rule for the timetable read (review, 22 Dec).
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    null
                } catch (_: Exception) {
                    null
                }
                lock.withLock {
                    when (answer) {
                        is TimetableResult.Ok -> {
                            for ((f, t) in pairs) {
                                val timetableRows = timetableRouteTrips(
                                    trips = answer.trips,
                                    fromId = f.id,
                                    toId = t.id,
                                ).filter {
                                    it.date == query.date
                                }

                                for (train in timetableRows) {
                                    rows += UnifiedMerge.fromRail(
                                        train = train,
                                        timetableReadAt = answer.readAt,
                                    )
                                }
                            }
                        }

                        is TimetableResult.Error,
                        null -> {
                            issues += UnifiedIssue(
                                UnifiedIssueKind.TIMETABLE_UNAVAILABLE,
                                "جدول اليوم الكامل ما اتحمّلش، فممكن يكون فيه قطارات تانية مش ظاهرة.",
                            )
                        }
                    }
                    publish(progress(UnifiedOperatorStatus.LOADING))
                }
            }

            for (batch in pairs.chunked(maxParallelRailPairs)) {

                val answers = batch.map { (f, t) ->
                    async {
                        val answer = try {
                            railPermits.withPermit {
                                enrApi.fetchDayBoard(
                                    f,
                                    t,
                                    query.date,
                                )
                            }
                        } catch (cancelled: CancellationException) {
                            // Only OUR cancellation aborts the operator (review, 22 Dec): TimeoutCancellation is a
                            // CancellationException too, so one slow pair rethrown from here killed the whole
                            // operator job and every pair that had already answered was lost. ensureActive() asks
                            // whether this coroutine is really cancelled; if it is not, the pair simply failed.
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            null
                        } catch (_: Exception) {
                            null
                        }

                        Triple(f, t, answer)
                    }
                }.awaitAll()

                lock.withLock {
                for ((f, t, answer) in answers) {
                    completed++

                    when (answer) {

                        is DayResult.Ok -> {
                            successful++

                            if (answer.skipped > 0) {
                                issues += UnifiedIssue(
                                    UnifiedIssueKind.INVALID_SOURCE_ROW,
                                    "في قطارات من الرد الرسمي بياناتها ما اتطابقتش، فمش معروضة.",
                                )
                            }

                            for (train in answer.trains) {
                                val row =
                                    UnifiedMerge.fromRail(train)

                                if (
                                    train.from.id != f.id ||
                                    train.to.id != t.id ||
                                    train.date != query.date ||
                                    row.departure?.toLocalDate() !=
                                    query.date
                                ) {
                                    issues += UnifiedIssue(
                                        UnifiedIssueKind.INVALID_SOURCE_ROW,
                                        "في قطار بيانات محطاته أو تاريخه مش مطابقة للبحث.",
                                    )
                                    continue
                         
       }

                                rows += row
                            }
                        }

                        is DayResult.Empty -> {
                            // Valid empty sales response; not sold out.
                            successful++
                        }

                        is DayResult.Unlinked -> {
                            issues += UnifiedIssue(
                                UnifiedIssueKind.NO_MATCH,
                                "المحطة دي مش مربوطة بالحجز الرسمي للقطارات.",
                            )
                        }

                        is DayResult.Invalid -> {
                            issues += UnifiedIssue(
                                UnifiedIssueKind.INVALID_REQUEST,
                                "الحجز الرسمي ما قبلش المحطتين أو التاريخ.",
                            )
                        }

                        is DayResult.Error -> {
                            issues += UnifiedIssue(
                                if (answer.reason == "no response") {
                                    UnifiedIssueKind.NO_RESPONSE
                                } else {
                                    UnifiedIssueKind.UNREADABLE_RESPONSE
                                },
                                "معرفناش نقرا رحلات الحجز الرسمي للقطارات دلوقتي.",
                            )
                        }

                        null -> {
                            issues += UnifiedIssue(
                                UnifiedIssueKind.NO_RESPONSE,
                                "الحجز الرسمي للقطارات ما ردّش.",
                            )
                        }
                    }
                }

                // Publish sales rows as each batch lands.
                publish(progress(UnifiedOperatorStatus.LOADING))
                }
            }

            // The merge happened when the timetable answered; this only makes sure it did.
            timetableJob.join()
        }

        /*
         * If sales failed but a timetable is available, keep the
         * timetable rows and their unknown fares/seats.
         */
        val finalStatus = when {
            successful == 0 && rows.isEmpty() ->
                UnifiedOperatorStatus.FAILED

            issues.isNotEmpty() ->
                UnifiedOperatorStatus.PARTIAL

            rows.isEmpty() ->
                UnifiedOperatorStatus.EMPTY

            else ->
                UnifiedOperatorStatus.RESULTS
        }

        publish(progress(finalStatus))
    }

    private fun sameStation(
        initial: UnifiedOperatorResult,
    ): UnifiedOperatorResult =
        initial.copy(
            status = UnifiedOperatorStatus.UNMATCHED,
            issues = listOf(
                UnifiedIssue(
                    UnifiedIssueKind.SAME_STOP,
                    "المكانين بيطابقوا نفس محطة الشركة، فمفيش مسار مختلف نقدر نسأل عنه.",
                ),
            ),
        )

    private fun busIssue(
        error: BusError,
    ): UnifiedIssue =
        when (error) {

            BusError.BadRequest -> UnifiedIssue(
                UnifiedIssueKind.INVALID_REQUEST,
                "الشركة ما قبلتش بيانات طلب الرحلة.",
            )

            BusError.UpstreamUnreachable -> UnifiedIssue(
                UnifiedIssueKind.NO_RESPONSE,
                "الشركة ما ردّتش دلوقتي. جرّب تاني.",
            )

            BusError.UpstreamUnreadable -> UnifiedIssue(
                UnifiedIssueKind.UNREADABLE_RESPONSE,
                "وصل رد من الشركة، بس مقدرناش نقرأ الرحلات بثقة.",
            )

            BusError.Gated -> UnifiedIssue(
                UnifiedIssueKind.ACCESS_RESTRICTED,
                "الشركة مش موقّرة قراءة الرحلات من هنا دلوقتي. راجع الحجز الرسمي.",
            )
        }
}
