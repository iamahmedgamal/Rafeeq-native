package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * City -> company stations (Muse's decision, 2026-12-15): the picker keeps its cities, and the board tries
 * the company's own stations inside the chosen city before it says there are no trips.
 */
class BusStationExpansionTest {

    private fun gobusStation(id: String, name: String, region: String?, from: Boolean = true, to: Boolean = true) =
        BusPlace(
            id = id,
            name = name,
            region = region,
            operator = BusOperatorIds.GOBUS,
            sells = from || to,
            sellsFrom = from,
            sellsTo = to,
        )

    private val gobusPlaces = listOf(
        gobusStation("615", "هايبر وان", "القاهرة", from = false, to = false),
        gobusStation("8", "عبد المنعم رياض", "القاهرة"),
        gobusStation("15", "الجيزة", "القاهرة"),
        gobusStation("85", "رمسيس", "القاهرة"),
        gobusStation("64", "سيدي جابر _ سموحة", "الاسكندرية"),
        gobusStation("18", "محرم بك", "الاسكندرية"),
    )

    /** The picker's own entry for a city: served by SuperJet/BlueBus only, so GoBus has no place under it. */
    private val cairoCity = UnifiedBusPlace(
        key = normaliseBusPlaceName("القاهرة"),
        displayName = "القاهرة",
        nameEn = "Cairo",
        byOperator = mapOf(
            BusOperatorIds.SUPERJET to listOf(
                BusPlace("EGCAI", "القاهرة", null, BusOperatorIds.SUPERJET, true, true, true)
            )
        ),
    )

    private val alexCity = UnifiedBusPlace(
        key = normaliseBusPlaceName("الإسكندرية"),
        displayName = "الإسكندرية",
        nameEn = "Alexandria",
        byOperator = mapOf(
            BusOperatorIds.SUPERJET to listOf(
                BusPlace("EGALE", "الإسكندرية", null, BusOperatorIds.SUPERJET, true, true, true)
            )
        ),
    )

    @Test
    fun cityPickExpandsToTheCompanysStationsInsideIt() {
        val froms = BusStationExpansion.stationsFor(cairoCity, BusOperatorIds.GOBUS, gobusPlaces, departure = true)
        assertEquals(listOf("8", "15", "85"), froms.map { it.id })

        val tos = BusStationExpansion.stationsFor(alexCity, BusOperatorIds.GOBUS, gobusPlaces, departure = false)
        assertEquals(listOf("64", "18"), tos.map { it.id })
    }

    @Test
    fun stationPickStaysThatStation() {
        val station = UnifiedBusPlace(
            key = normaliseBusPlaceName("عبد المنعم رياض"),
            displayName = "عبد المنعم رياض",
            nameEn = null,
            byOperator = mapOf(BusOperatorIds.GOBUS to listOf(gobusPlaces[1])),
        )
        val froms = BusStationExpansion.stationsFor(station, BusOperatorIds.GOBUS, gobusPlaces, departure = true)
        assertEquals(listOf("8"), froms.map { it.id })
    }

    @Test
    fun directionFlagsAreRespected() {
        // هايبر وان sells in neither direction and must never be offered.
        val alexFrom = BusStationExpansion.stationsFor(alexCity, BusOperatorIds.GOBUS, gobusPlaces, departure = true)
        assertTrue(alexFrom.none { it.id == "615" })
    }

    @Test
    fun unknownCityIsAnHonestEmpty() {
        val nowhere = cairoCity.copy(key = normaliseBusPlaceName("أسوان"), displayName = "أسوان")
        assertTrue(
            BusStationExpansion.stationsFor(nowhere, BusOperatorIds.GOBUS, gobusPlaces, departure = true).isEmpty()
        )
        assertTrue(BusStationExpansion.pairs(nowhere, alexCity, BusOperatorIds.GOBUS, gobusPlaces).isEmpty())
    }

    @Test
    fun pairsAreEveryStationCombinationUnderTheCap() {
        val pairs = BusStationExpansion.pairs(cairoCity, alexCity, BusOperatorIds.GOBUS, gobusPlaces, cap = 4)
        assertEquals(listOf("8" to "64", "8" to "18", "15" to "64", "15" to "18"), pairs.map { it.first.id to it.second.id })
    }

    // ── Super Jet: its city id is not a searchable end (measured 19 Dec) ────────────────────────────────

    private fun sjPlace(id: String, name: String, region: String?) =
        BusPlace(id = id, name = name, region = region, operator = BusOperatorIds.SUPERJET,
            sells = true, sellsFrom = true, sellsTo = true)

    /** The picker's «سوهاج»: a Super Jet city with no Distribusion code, so `isCity` is false for it. */
    private val sohagCity = UnifiedBusPlace(
        key = normaliseBusPlaceName("سوهاج"),
        displayName = "سوهاج",
        nameEn = null,
        byOperator = mapOf(BusOperatorIds.SUPERJET to listOf(sjPlace("sj-city:27", "سوهاج", null))),
    )

    private val sohagStations = listOf(
        sjPlace("sj-station:120", "سوهاج", "سوهاج"),
        sjPlace("sj-station:121", "جرجا", "سوهاج"),
        sjPlace("sj-station:122", "طهطا", "سوهاج"),
        sjPlace("sj-station:123", "البلينا", "سوهاج"),
    )

    @Test
    fun aSuperJetCityPickAsksItsStationsNotTheUnsearchableCityId() {
        val froms = BusStationExpansion.stationsFor(sohagCity, BusOperatorIds.SUPERJET, sohagStations, departure = true)
        assertEquals(listOf("sj-station:120", "sj-station:121", "sj-station:122", "sj-station:123"), froms.map { it.id })
        assertTrue("the city id itself must not be asked", froms.none { it.id.startsWith("sj-city:") })
    }

    @Test
    fun aCityWithNoStationsUnderItStillFallsBackToItsOwnPlace() {
        val lonely = UnifiedBusPlace(
            key = normaliseBusPlaceName("الطور"),
            displayName = "الطور",
            nameEn = null,
            byOperator = mapOf(BusOperatorIds.SUPERJET to listOf(sjPlace("sj-city:31", "الطور", null))),
        )
        val froms = BusStationExpansion.stationsFor(lonely, BusOperatorIds.SUPERJET, sohagStations, departure = true)
        assertEquals(listOf("sj-city:31"), froms.map { it.id })
    }

    @Test
    fun aStationPickStaysThatOneStation() {
        val gorgo = UnifiedBusPlace(
            key = normaliseBusPlaceName("جرجا"),
            displayName = "جرجا",
            nameEn = null,
            byOperator = mapOf(BusOperatorIds.SUPERJET to listOf(sjPlace("sj-station:121", "جرجا", "سوهاج"))),
        )
        val froms = BusStationExpansion.stationsFor(gorgo, BusOperatorIds.SUPERJET, sohagStations, departure = true)
        assertEquals(listOf("sj-station:121"), froms.map { it.id })
    }
}
