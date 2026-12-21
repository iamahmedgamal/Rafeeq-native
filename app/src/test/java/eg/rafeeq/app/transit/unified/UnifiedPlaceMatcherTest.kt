package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.trains.EnrStations
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedPlaceMatcherTest {

    private val go = BusOperatorIds.GOBUS
    private val high = BusOperatorIds.HIGHJET

    private fun stop(
        id: String,
        name: String,
        region: String? = null,
        operator: String = go,
        sellsFrom: Boolean = true,
        sellsTo: Boolean = true,
        cityCode: String? = null,
    ) = BusPlace(
        id = id,
        name = name,
        region = region,
        operator = operator,
        sells = sellsFrom || sellsTo,
        sellsFrom = sellsFrom,
        sellsTo = sellsTo,
        cityCode = cityCode,
    )

    @Test
    fun arabicSpellingDifferencesMatch() {

        val result = UnifiedPlaceMatcher.matchBus(
            wanted = UnifiedPlace(
                "الإسكندرية",
                UnifiedPlaceKind.STOP,
            ),
            operatorId = go,
            operatorPlaces = listOf(
                stop("1", "الاسكندريه"),
            ),
            departure = true,
        )

        assertTrue(result is PlaceMatch.Matched)

        result as PlaceMatch.Matched

        assertEquals("1", result.places.single().id)
        assertEquals(
            MatchConfidence.EXACT_NAME,
            result.confidence,
        )
    }

    @Test
    fun goBusCityExpandsUsingPublishedRegion() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace("القاهرة"),
            go,
            listOf(
                stop("1", "الترجمان", "القاهره"),
                stop("2", "عبد المنعم رياض", "القاهرة"),
                stop("3", "سيدي جابر", "الإسكندرية"),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals(
            setOf("1", "2"),
            result.places.map { it.id }.toSet(),
        )

        assertEquals(
            MatchConfidence.VERIFIED_CITY_MEMBERSHIP,
            result.confidence,
        )
    }

    @Test
    fun namedStopNeverWidensToEntireCity() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                "الترجمان",
                UnifiedPlaceKind.STOP,
            ),
            go,
            listOf(
                stop("1", "الترجمان", "القاهرة"),
                stop("2", "رمسيس", "القاهرة"),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals(
            listOf("1"),
            result.places.map { it.id },
        )
    }

    @Test
    fun highJetExactStopWithoutRegionIsAccepted() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                "الترجمان",
                UnifiedPlaceKind.STOP,
            ),
            high,
            listOf(
                stop(
                    "10",
                    "الترجمان",
                    operator = high,
                ),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals(
            MatchConfidence.EXACT_NAME,
            result.confidence,
        )

        assertEquals("10", result.places.single().id)
    }

    @Test
    fun highJetDoesNotInventCairoMembership() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace("القاهرة"),
            high,
            listOf(
                stop("10", "الترجمان", operator = high),
                stop("11", "رمسيس", operator = high),
            ),
            departure = true,
        )

        result as PlaceMatch.Refused

        assertEquals(
            UnifiedIssueKind.UNVERIFIED_REGION,
            result.issue.kind,
        )
    }

    @Test
    fun highJetPublishedCityNameCanMatchExactly() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace("القاهرة"),
            high,
            listOf(
                stop("10", "القاهره", operator = high),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals("10", result.places.single().id)

        assertEquals(
            MatchConfidence.EXACT_NAME,
            result.confidence,
        )
    }

    @Test
    fun highJetRegionRequirementCannotBeGuessed() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                name = "الترجمان",
                kind = UnifiedPlaceKind.STOP,
                region = "القاهرة",
            ),
            high,
            listOf(
                stop("10", "الترجمان", operator = high),
            ),
            departure = true,
        )

        result as PlaceMatch.Refused

        assertEquals(
            UnifiedIssueKind.UNVERIFIED_REGION,
            result.issue.kind,
        )
    }

    @Test
    fun duplicateUnqualifiedStopIdsAreRefused() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                "الموقف",
                UnifiedPlaceKind.STOP,
            ),
            go,
            listOf(
                stop("1", "الموقف", "القاهرة"),
                stop("2", "الموقف", "الجيزة"),
            ),
            departure = true,
        )

        result as PlaceMatch.Refused

        assertEquals(
            UnifiedIssueKind.AMBIGUOUS_MATCH,
            result.issue.kind,
        )
    }

    @Test
    fun explicitRegionDisambiguatesStop() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                name = "الموقف",
                kind = UnifiedPlaceKind.STOP,
                region = "الجيزة",
            ),
            go,
            listOf(
                stop("1", "الموقف", "القاهرة"),
                stop("2", "الموقف", "الجيزة"),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals("2", result.places.single().id)
    }

    @Test
    fun wrongDirectionIsNotNoService() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace(
                "الترجمان",
                UnifiedPlaceKind.STOP,
            ),
            go,
            listOf(
                stop(
                    id = "1",
                    name = "الترجمان",
                    sellsFrom = false,
                    sellsTo = true,
                ),
            ),
            departure = true,
        )

        result as PlaceMatch.Refused

        assertEquals(
            UnifiedIssueKind.WRONG_DIRECTION,
            result.issue.kind,
        )
    }

    @Test
    fun distribusionCityCodeIsUsedDirectly() {

        val superJet = BusOperatorIds.SUPERJET

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace("القاهرة"),
            superJet,
            listOf(
                stop(
                    id = "EGCAI",
                    name = "القاهره",
                    operator = superJet,
                    cityCode = "EGCAI",
                ),
            ),
            departure = true,
        )

        result as PlaceMatch.Matched

        assertEquals(
            "EGCAI",
            result.places.single().id,
        )
    }

    @Test
    fun anotherOperatorsStopsCannotBeUsed() {

        val result = UnifiedPlaceMatcher.matchBus(
            UnifiedPlace("القاهرة"),
            go,
            listOf(
                stop("10", "القاهرة", operator = high),
            ),
            departure = true,
        )

        assertTrue(result is PlaceMatch.Refused)
    }

    @Test
    fun cairoRailCityIncludesRamsesAndBashteel() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("القاهرة"),
        )

        result as PlaceMatch.Matched

        assertEquals(
            setOf("القاهره", "صعيد مصر"),
            result.places.map { it.ar }.toSet(),
        )
    }

    @Test
    fun ramsesNeverExpandsToBashteel() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace(
                "رمسيس",
                UnifiedPlaceKind.STOP,
            ),
        )

        result as PlaceMatch.Matched

        assertEquals(
            "القاهره",
            result.places.single().ar,
        )
    }

    @Test
    fun bashteelResolvesToVerifiedUpperEgyptId() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace(
                "بشتيل الجديدة",
                UnifiedPlaceKind.STOP,
            ),
        )

        result as PlaceMatch.Matched

        val expected =
            EnrStations.ALL.single { it.ar == "صعيد مصر" }

        assertEquals(
            expected.id,
            result.places.single().id,
        )

        assertEquals(
            MatchConfidence.VERIFIED_ALIAS,
            result.confidence,
        )
    }

    @Test
    fun alexandriaCityIncludesSidiGaber() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("الاسكندريه"),
        )

        result as PlaceMatch.Matched

        assertEquals(
            setOf("الاسكندريه", "سيدي جابر"),
            result.places.map { it.ar }.toSet(),
        )
    }

    @Test
    fun sidiGaberNeverExpandsToAlexandriaStation() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace(
                "سيدي جابر",
                UnifiedPlaceKind.STOP,
            ),
        )

        result as PlaceMatch.Matched

        assertEquals(
            "سيدي جابر",
            result.places.single().ar,
        )
    }

    @Test
    fun newMinyaIsNotMinya() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("المنيا الجديدة"),
        )

        assertTrue(result is PlaceMatch.Refused)
    }

    @Test
    fun newCairoIsNotCairo() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("القاهرة الجديدة"),
        )

        assertTrue(result is PlaceMatch.Refused)
    }

    @Test
    fun qenaIsNotQanater() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("شبين القناطر"),
        )

        assertTrue(result is PlaceMatch.Refused)
    }

    @Test
    fun blankInputIsRefused() {

        val result = UnifiedPlaceMatcher.matchRail(
            UnifiedPlace("   "),
        )

        assertTrue(result is PlaceMatch.Refused)
    }
}
