package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusApi
import eg.rafeeq.app.transit.bus.BusError
import eg.rafeeq.app.transit.bus.BusOperatorDescriptor
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusOperatorKind
import eg.rafeeq.app.transit.bus.BusOperatorProvider
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.BusPlacesResult
import eg.rafeeq.app.transit.bus.BusSeatMapResult
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.BusTripsResult
import eg.rafeeq.trains.CAIRO_ZONE
import eg.rafeeq.trains.EnrApi
import eg.rafeeq.trains.EnrHttp
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger

class UnifiedTransportEngineTest {

    private val day =
        LocalDate.now(CAIRO_ZONE).plusDays(1)

    /*
     * This intentionally avoids Android org.json in a JVM unit test.
     * The stub supplies an unreachable ENR API.
     */
    private val offlineRail = EnrApi(
        http = object : EnrHttp {
            override suspend fun get(
                url: String,
            ): String? = null
        },
    )

    private fun station(
        operator: String,
        id: String,
        name: String,
        region: String? = null,
    ) = BusPlace(
        id = id,
        name = name,
        region = region,
        operator = operator,
        sells = true,
        sellsFrom = true,
        sellsTo = true,
    )

    private fun standardPlaces(
        operator: String,
    ) = listOf(
        station(operator, "1", "القاهرة"),
        station(operator, "2", "الإسكندرية"),
    )

    private fun answer(
        operator: String,
        day: LocalDate,
    ): BusTripsResult.Ok {

        val trip = BusTrip(
            id = "$operator:test",
            operator = operator,
            departAt = "${day}T08:00",
            arriveAt = "${day}T11:00",
            durationMin = 180,
            className = null,
            fromName = "القاهرة",
            toName = "الإسكندرية",
            fareEgp = 150.0,
            seatsLeft = 7,
            bookable = true,
        )

        return BusTripsResult.Ok(
            operator = operator,
            trips = listOf(trip),
            readAt = Instant.now(),
            sourceUrl = "https://example.test/api",
            bookUrl = "https://example.test/book",
        )
    }

    private class FakeProvider(
        id: String,
        private val stops: List<BusPlace>,
        private val readTrips: suspend (
            BusPlace,
            BusPlace,
            LocalDate,
        ) -> BusTripsResult,
    ) : BusOperatorProvider {

        val requests = AtomicInteger()

        override val descriptor =
            BusOperatorDescriptor(
                id = id,
                nameAr = id,
                kind = BusOperatorKind.LIVE,
                siteUrl = "https://example.test",
            )

        override suspend fun places(
            api: BusApi,
        ): BusPlacesResult =
            BusPlacesResult.Ok(
                operator = descriptor.id,
                places = stops,
                routes = emptyList(),
                readAt = Instant.now(),
                sourceUrl = "https://example.test/places",
            )

        override suspend fun trips(
            api: BusApi,
            from: BusPlace,
            to: BusPlace,
            date: LocalDate,
        ): BusTripsResult {
            requests.incrementAndGet()
            return readTrips(from, to, date)
        }

        override suspend fun seats(
            api: BusApi,
            trip: BusTrip,
        ): BusSeatMapResult =
            BusSeatMapResult.Failed(
                operator = descriptor.id,
                error = BusError.BadRequest,
                readAt = Instant.now(),
                sourceUrl = "",
            )

        override fun bookUrl(
            from: BusPlace?,
            to: BusPlace?,
            date: LocalDate?,
        ): String = "https://example.test/book"
    }

    @Test
    fun fastOperatorPublishesBeforeHangingOperatorTimesOut() =
        runBlocking {

            val go = BusOperatorIds.GOBUS
            val high = BusOperatorIds.HIGHJET

            val fast = FakeProvider(
                go,
                standardPlaces(go),
            ) { _, _, date ->
                answer(go, date)
            }

            val hanging = FakeProvider(
                high,
                standardPlaces(high),
            ) { _, _, _ ->
                awaitCancellation()
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = listOf(fast, hanging),
                searchTimeoutMs = 1_500L,
            )

            try {
                val emissions = withTimeout(6_000L) {
                    engine.search(
                        "القاهرة",
                        "الإسكندرية",
                        day,
                    ).toList()
                }

                assertTrue(
                    emissions.any { state ->
                        state.departures.any {
                            it.operatorId == go
                        } &&
                            state.operators.any {
                                it.operatorId == high &&
                                    it.status ==
                                    UnifiedOperatorStatus.LOADING
                            }
                    },
                )

                val final = emissions.last()

                assertTrue(final.isComplete)

                assertEquals(
                    UnifiedOperatorStatus.TIMED_OUT,
                    final.operators.single {
                        it.operatorId == high
                    }.status,
                )

                assertEquals(
                    1,
                    final.departures.count {
                        it.operatorId == go
                    },
                )
            } finally {
                engine.close()
            }
        }

    @Test
    fun unmatchedHighJetStopDoesNotTriggerTripRequest() =
        runBlocking {

            val high = BusOperatorIds.HIGHJET

            val provider = FakeProvider(
                high,
                listOf(
                    station(high, "1", "الترجمان"),
                    station(high, "2", "سيدي جابر"),
                ),
            ) { _, _, date ->
                answer(high, date)
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = listOf(provider),
                searchTimeoutMs = 2_000L,
            )

            try {
                val final = engine.search(
                    "القاهرة",
                    "الإسكندرية",
                    day,
                ).toList().last()

                val highResult = final.operators.single {
                    it.operatorId == high
                }

                assertEquals(
                    UnifiedOperatorStatus.UNMATCHED,
                    highResult.status,
                )

                assertEquals(0, provider.requests.get())

                assertTrue(
                    highResult.issues.any {
                        it.kind ==
                            UnifiedIssueKind.UNVERIFIED_REGION
                    },
                )
            } finally {
                engine.close()
            }
        }

    @Test
    fun unreachableOperatorHasExplicitFailure() =
        runBlocking {

            val go = BusOperatorIds.GOBUS

            val provider = FakeProvider(
                go,
                standardPlaces(go),
            ) { _, _, _ ->
                BusTripsResult.Failed(
                    operator = go,
                    error = BusError.UpstreamUnreachable,
                    readAt = Instant.now(),
                    sourceUrl = "https://example.test/api",
                    bookUrl = "https://example.test/book",
                )
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = listOf(provider),
            )

            try {
                val final = engine.search(
                    "القاهرة",
                    "الإسكندرية",
                    day,
                ).toList().last()

                val result = final.operators.single {
                    it.operatorId == go
                }

                assertEquals(
                    UnifiedOperatorStatus.FAILED,
                    result.status,
                )

                assertTrue(result.departures.isEmpty())

                assertTrue(
                    result.issues.any {
                        it.kind == UnifiedIssueKind.NO_RESPONSE
                    },
                )
            } finally {
                engine.close()
            }
        }

    @Test
    fun emptySuccessIsNotNetworkFailure() =
        runBlocking {

            val go = BusOperatorIds.GOBUS

            val provider = FakeProvider(
                go,
                standardPlaces(go),
            ) { _, _, _ ->
                BusTripsResult.Ok(
                    operator = go,
                    trips = emptyList(),
                    readAt = Instant.now(),
                    sourceUrl = "https://example.test/api",
                    bookUrl = "https://example.test/book",
                )
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = listOf(provider),
            )

            try {
                val final = engine.search(
                    "القاهرة",
                    "الإسكندرية",
                    day,
                ).toList().last()

                val result = final.operators.single {
                    it.operatorId == go
                }

                assertEquals(
                    UnifiedOperatorStatus.EMPTY,
                    result.status,
                )

                assertTrue(result.issues.isEmpty())
                assertTrue(result.emptyMessageAr != null)
            } finally {
                engine.close()
            }
        }

    @Test
    fun failedPairPreservesSuccessfulStationPair() =
        runBlocking {

            val go = BusOperatorIds.GOBUS

            val provider = FakeProvider(
                go,
                listOf(
                    station(go, "1", "رمسيس", "القاهرة"),
                    station(go, "2", "الترجمان", "القاهرة"),
                    station(
                        go,
                        "3",
                        "سيدي جابر",
                        "الإسكندرية",
                    ),
                ),
            ) { from, _, date ->

                if (from.id == "1") {
                    answer(go, date)
                } else {
                    BusTripsResult.Failed(
                        operator = go,
                        error = BusError.UpstreamUnreachable,
                        readAt = Instant.now(),
                        sourceUrl = "https://example.test/api",
                        bookUrl = "https://example.test/book",
                    )
                }
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = listOf(provider),
            )

            try {
                val final = engine.search(
                    "القاهرة",
                    "الإسكندرية",
                    day,
                ).toList().last()

                val result = final.operators.single {
                    it.operatorId == go
                }

                assertEquals(
                    UnifiedOperatorStatus.PARTIAL,
                    result.status,
                )

                assertEquals(2, result.expectedPairs)
                assertEquals(2, result.completedPairs)
                assertEquals(1, result.departures.size)

                assertTrue(result.issues.isNotEmpty())
            } finally {
                engine.close()
            }
        }

    @Test
    fun allFourBusOperatorsRemainInResultAlongsideRail() =
        runBlocking {

            val ids = listOf(
                BusOperatorIds.GOBUS,
                BusOperatorIds.HIGHJET,
                BusOperatorIds.SUPERJET,
                BusOperatorIds.BLUEBUS,
            )

            val providers = ids.map { id ->
                FakeProvider(
                    id,
                    standardPlaces(id),
                ) { _, _, date ->
                    answer(id, date)
                }
            }

            val engine = UnifiedTransportEngine(
                enrApi = offlineRail,
                busProviders = providers,
            )

            try {
                val final = engine.search(
                    "القاهرة",
                    "الإسكندرية",
                    day,
                ).toList().last()

                assertEquals(
                    UnifiedOperatorIds.LIVE.toSet(),
                    final.operators.map {
                        it.operatorId
                    }.toSet(),
                )

                assertEquals(5, final.operators.size)
                assertEquals(4, final.departures.size)

                val rail = final.operators.single {
                    it.operatorId == UnifiedOperatorIds.ENR
                }

                assertEquals(
                    UnifiedOperatorStatus.FAILED,
                    rail.status,
                )

                assertTrue(final.isComplete)
            } finally {
                engine.close()
            }
        }
}
9. Engine usage

For a city-level search:

Kotlin
val engine = UnifiedTransportEngine()

val results = engine.search(
    from = "القاهرة",
    to = "الإسكندرية",
    date = LocalDate.now(CAIRO_ZONE).plusDays(1),
)

For a specific boarding station:

Kotlin
val results = engine.search(
    from = UnifiedPlace(
        name = "بشتيل",
        kind = UnifiedPlaceKind.STOP,
    ),
    to = UnifiedPlace(
        name = "سوهاج",
        kind = UnifiedPlaceKind.CITY,
    ),
    date = LocalDate.now(CAIRO_ZONE).plusDays(1),
)

The consuming layer collects successive results:

Kotlin
results.collect { result ->

    val orderedDepartures = result.departures

    val operatorStates = result.operators

    val stillWaiting = result.isLoading

    val incompleteCoverage = result.hasPartialCoverage
}
