package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.transit.bus.BusNormalizers
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.liveseats.GoBusLiveSeatsSource
import eg.rafeeq.app.transit.liveseats.LiveSeatsEngine
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.transit.ui.LiveSeatsBoardCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/**
 * The GoBus live-seat board, before and after the 2026-12-15 fix, on ONE route and ONE day:
 * القاهرة → الإسكندرية, 15/12/2026 (the day Ahmed's screenshot came from).
 *
 * The answers are the operator's own, recorded live on 2026-12-15 (see
 * `src/test/resources/gobus-live-2026-12-15.json`: regionsWithStations plus every getTrips answer the
 * sweep asks for). Nothing is invented: a URL that is not in the file reads as "no answer" and the board
 * says so, exactly as it would in the app.
 *
 * BEFORE (this shot): the picker value «القاهرة» was handed to GoBus as if it were a station code, GoBus
 * answered `[]`, and the board printed «مفيش رحلات راجعة للخط والتاريخ ده» — the empty seat board.
 * AFTER (the second shot): the city is expanded to the company's stations inside it (8 عبد المنعم رياض …
 * 64 سيدي جابر) and the same 23:00 bus answers with 10 of 13 seats free at 390 EGP.
 */
class GoBusLiveBoardShotTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1400)
    )

    private val day: LocalDate = LocalDate.parse("2026-12-15")

    private val fixture: Map<String, String> by lazy {
        val text = javaClass.classLoader!!
            .getResourceAsStream("gobus-live-2026-12-15.json")!!
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        (MiniJson.parse(text) as Map<*, *>).entries.associate { it.key as String to it.value as String }
    }

    /** Recorded answer for one URL; null when the file holds none (a read that failed). */
    private fun answer(url: String): Any? = fixture[url]?.let { MiniJson.parse(it) }

    private fun board(source: GoBusLiveSeatsSource): LiveSeatsResult = runBlocking {
        LiveSeatsEngine(listOf(source)).board(
            operator = BusOperatorIds.GOBUS,
            fromId = "القاهرة",
            toId = "الإسكندرية",
            date = day,
        )
    }

    @Test
    fun before_cityNameSentAsStationCode() {
        val result = board(
            GoBusLiveSeatsSource(
                getJson = { answer(it) },
                fromName = { "القاهرة" },
                toName = { "الإسكندرية" },
            )
        )
        paparazzi.snapshot("gobus_seats_before") {
            RafeeqTheme { LiveSeatsBoardCard("المقاعد الحية — جو باص", result) }
        }
    }

    @Test
    fun after_cityExpandedToTheCompanysStations() {
        val result = board(
            GoBusLiveSeatsSource(
                getJson = { answer(it) },
                fromName = { "القاهرة" },
                toName = { "الإسكندرية" },
                stations = { goBusStations() },
                pause = {},
                paceMs = 0,
            )
        )
        paparazzi.snapshot("gobus_seats_after") {
            RafeeqTheme { LiveSeatsBoardCard("المقاعد الحية — جو باص", result) }
        }
    }

    /** The operator's own station list, parsed from the recorded regionsWithStations answer. */
    private fun goBusStations() = BusNormalizers.normalizeGoBusPlaces(
        answer("https://go-bus.com/api/regionsWithStations")
    )
}
