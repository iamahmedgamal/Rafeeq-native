package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PublicTransitLogicTest {

    private fun bus(
        no: String = "نقل جماعي 1",
        type: String = "شركات النقل الجماعي",
        from: String = "المظلات",
        to: String = "التجمع الأول",
        route: String = "المظلات – السواح – روكسي – التجمع الأول",
        fare: String? = null,
        fareVerifiedAt: String? = null,
        source: String? = null,
        reviewedAt: String? = null,
    ): JMap = linkedMapOf(
        "no" to no, "type" to type, "from" to from, "to" to to, "route" to route,
        "fare" to fare, "fareVerifiedAt" to fareVerifiedAt,
        "source" to source, "reviewedAt" to reviewedAt,
    )

    @Test fun minibusKindMatchesTypeOrNumber() {
        assertTrue(PublicTransitLogic.isMinibus(bus(no = "ميني باص A9", type = "ميني باص")))
        assertTrue(PublicTransitLogic.isMinibus(bus(type = "ميني باص")))
        assertFalse(PublicTransitLogic.isMinibus(bus()))
        assertTrue(PublicTransitLogic.matchesKind(bus(), PublicTransitLogic.KIND_REGULAR))
        assertFalse(PublicTransitLogic.matchesKind(bus(), PublicTransitLogic.KIND_MINIBUS))
        assertTrue(PublicTransitLogic.matchesKind(bus(), PublicTransitLogic.KIND_ALL))
    }

    @Test fun finderRequiresExactPlaceInTravelOrder() {
        val row = bus()
        assertTrue(PublicTransitLogic.matchesFinder(row, "المظلات", "التجمع الأول"))
        assertTrue(PublicTransitLogic.matchesFinder(row, "السواح", "روكسي"))
        assertFalse(PublicTransitLogic.matchesFinder(row, "روكسي", "السواح"))
        assertFalse(PublicTransitLogic.matchesFinder(row, "التجمع الأول", "المظلات"))
        // Exact after normalisation only — a partial name never matches.
        assertFalse(PublicTransitLogic.matchesFinder(row, "المظل", ""))
        // Hamza/ya spelling variants normalise to the same place.
        assertTrue(PublicTransitLogic.matchesFinder(row, "المظلات", "التجمع الاول"))
        assertTrue(PublicTransitLogic.matchesFinder(row, "", ""))
        assertTrue(PublicTransitLogic.matchesFinder(row, "روكسي", ""))
        assertFalse(PublicTransitLogic.matchesFinder(row, "روكسي", "روكسي"))
    }

    @Test fun finderPlacesDeduplicateByNormalisedKey() {
        val places = PublicTransitLogic.finderPlaces(
            listOf(bus(), bus(no = "2", from = "المظلات", to = "روكسي", route = "المظلات – روكسي")),
        )
        assertEquals(places.size, places.map { Catalog.searchKey(it) }.distinct().size)
        assertTrue(places.contains("المظلات"))
        assertTrue(places.contains("التجمع الأول"))
    }

    @Test fun farePrintsOnlyWithSourceAndDate() {
        assertEquals("السعر غير منشور", PublicTransitLogic.fareLabel(bus(fare = null)))
        // Amount alone, no source/date: hidden.
        assertEquals("الأجرة غير موثقة حالياً", PublicTransitLogic.fareLabel(bus(fare = "19 ج.م")))
        // Dated source: amount prints (source line renders beside it).
        assertEquals(
            "19 ج.م",
            PublicTransitLogic.fareLabel(
                bus(fare = "19 ج.م", source = "https://www.cairo.gov.eg/x.pdf", reviewedAt = "2026-11-28"),
            ),
        )
        assertFalse(PublicTransitLogic.fareIsVerified(bus(fare = "19 ج.م")))
        assertTrue(
            PublicTransitLogic.fareIsVerified(
                bus(fare = "19 ج.م", fareVerifiedAt = "2026-12-09", source = "https://www.cairo.gov.eg/x.pdf"),
            ),
        )
    }

    @Test fun standRoutesArePerRouteRowsDeduplicated() {
        val hub: JMap = linkedMapOf(
            "hub" to "موقف المنيب",
            "routes" to listOf("الفيوم", "بني سويف", " الفيوم ", "", "حلوان والمعادي (الدائري)"),
        )
        assertEquals(listOf("الفيوم", "بني سويف", "حلوان والمعادي (الدائري)"), PublicTransitLogic.standRoutes(hub))
        assertEquals(emptyList<String>(), PublicTransitLogic.standRoutes(linkedMapOf("hub" to "x")))
    }

    @Test fun filterCombinesKindFinderAndText() {
        val rows = listOf(
            bus(),
            bus(no = "ميني باص A9", type = "ميني باص", from = "رمسيس", to = "العباسية", route = "رمسيس – العباسية"),
        )
        assertEquals(listOf(0), PublicTransitLogic.filterPublic(rows, "", PublicTransitLogic.KIND_REGULAR, "", ""))
        assertEquals(listOf(1), PublicTransitLogic.filterPublic(rows, "", PublicTransitLogic.KIND_MINIBUS, "", ""))
        assertEquals(listOf(0), PublicTransitLogic.filterPublic(rows, "", PublicTransitLogic.KIND_ALL, "السواح", "روكسي"))
        assertEquals(listOf(1), PublicTransitLogic.filterPublic(rows, "A9", PublicTransitLogic.KIND_ALL, "", ""))
        assertEquals(emptyList<Int>(), PublicTransitLogic.filterPublic(rows, "غير موجود", PublicTransitLogic.KIND_ALL, "", ""))
    }

    @Test fun standCitiesStartWithAll() {
        val hubs = listOf(
            linkedMapOf<String, Any?>("city" to "القاهرة"),
            linkedMapOf<String, Any?>("city" to "الجيزة"),
            linkedMapOf<String, Any?>("city" to "القاهرة"),
        )
        assertEquals(listOf("الكل", "القاهرة", "الجيزة"), PublicTransitLogic.standCities(hubs))
    }
}
