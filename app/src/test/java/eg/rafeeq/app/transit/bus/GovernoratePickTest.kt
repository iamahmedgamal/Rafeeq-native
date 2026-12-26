package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * محافظة ← مدينة: the two levels above the station list. The rule that matters most here is the last test — every
 * place the operators published must come out of the index somewhere, grouped or in the unlinked section. A place
 * that falls out of the picker is a trip the rider cannot find.
 */
class GovernoratePickTest {

    private fun place(
        key: String,
        name: String,
        region: String? = null,
        operator: String = BusOperatorIds.GOBUS,
    ) = UnifiedBusPlace(
        key = key,
        displayName = name,
        nameEn = null,
        byOperator = mapOf(operator to emptyList()),
        regionKey = region?.let { normaliseBusPlaceName(it) },
        regionName = region,
    )

    private val cities = mapOf(
        normaliseBusPlaceName("الغردقة") to CityGovernorate("الغردقة", "البحر الأحمر", "https://osm/1", null),
        normaliseBusPlaceName("شرم الشيخ") to CityGovernorate("شرم الشيخ", "جنوب سيناء", "https://osm/2", null),
        normaliseBusPlaceName("القاهرة") to CityGovernorate("القاهرة", "القاهرة", "https://osm/3", null),
        normaliseBusPlaceName("سيشل امواج") to CityGovernorate("سيشل امواج", null, null, "مفيش مطابقة"),
    )

    private val highJet = mapOf(
        normaliseBusPlaceName("nasr city") to HighJetStop("nasr city", "مدينة نصر", "القاهرة", "https://highjet/branches"),
    )

    @Test fun aStationSitsUnderTheCityItsOperatorPublishes() {
        val index = buildGovernorateIndex(
            listOf(place("k1", "الغردقة - الميناء", region = "الغردقة")),
            cities,
        )
        assertEquals(listOf("البحر الأحمر"), index.governorates.map { it.governorate })
        assertEquals("الغردقة", index.citiesOf("البحر الأحمر").single().city)
        assertEquals(listOf("k1"), index.citiesOf("البحر الأحمر").single().placeKeys)
    }

    @Test fun aCityRowWithNoRegionIsItsOwnCity() {
        val index = buildGovernorateIndex(listOf(place("k2", "شرم الشيخ")), cities)
        assertEquals("جنوب سيناء", index.governorates.single().governorate)
        assertEquals("شرم الشيخ", index.governorates.single().cities.single().city)
    }

    @Test fun aHighJetStopGetsItsArabicNameAndGovernorateFromTheOperatorPage() {
        val index = buildGovernorateIndex(
            listOf(place("hj1", "nasr city", operator = BusOperatorIds.HIGHJET)),
            cities,
            highJet,
        )
        val gov = index.governorates.single()
        assertEquals("القاهرة", gov.governorate)
        assertEquals("مدينة نصر", gov.cities.single().city)
    }

    @Test fun aCityWithNoSourceGovernorateIsUnlinkedNotDropped() {
        val index = buildGovernorateIndex(
            listOf(place("k3", "الغردقة - الميناء", region = "الغردقة"), place("k4", "سيشل امواج")),
            cities,
        )
        assertEquals(listOf("سيشل امواج"), index.unlinked.map { it.city })
        assertEquals(listOf("k4"), index.unlinked.single().placeKeys)
    }

    @Test fun everyPlaceComesOutSomewhere() {
        val places = listOf(
            place("a", "الغردقة - الميناء", region = "الغردقة"),
            place("b", "شرم الشيخ"),
            place("c", "سيشل امواج"),
            place("d", "nasr city", operator = BusOperatorIds.HIGHJET),
            place("e", "اسم مش في الجدول خالص"),
        )
        val index = buildGovernorateIndex(places, cities, highJet)
        assertEquals(places.map { it.key }.toSet(), index.allPlaceKeys())
        assertEquals(5, index.allPlaceKeys().size)
    }

    @Test fun theTableIgnoresRowsWithoutACityAndKeepsTheRest() {
        val root = mapOf<String, Any?>(
            "rows" to listOf(
                mapOf("city" to "الغردقة", "governorate" to "البحر الأحمر", "source" to "https://osm/1"),
                mapOf("city" to "  ", "governorate" to "القاهرة"),
                mapOf("city" to "سيشل امواج", "governorate" to null),
            ),
        )
        val table = cityGovernorateTable(root)
        assertEquals(2, table.size)
        assertEquals("البحر الأحمر", table[normaliseBusPlaceName("الغردقة")]?.governorate)
        assertEquals(null, table[normaliseBusPlaceName("سيشل امواج")]?.governorate)
        assertTrue(table.values.all { it.city.isNotBlank() })
    }

    // ── the trip planner's quick picks come from the table, not from code ────────────────────────────────

    @Test
    fun quickPicksComeFromTheTableWithTheMostServedFirst() {
        val table = mapOf(
            normaliseBusPlaceName("القاهرة") to CityGovernorate("القاهرة", "القاهرة", "s", null, listOf("GoBus", "Super Jet")),
            normaliseBusPlaceName("الغردقة") to CityGovernorate("الغردقة", "البحر الأحمر", "s", null, listOf("GoBus", "Super Jet")),
            normaliseBusPlaceName("أسوان") to CityGovernorate("أسوان", "أسوان", "s", null, listOf("Super Jet")),
            normaliseBusPlaceName("دهب") to CityGovernorate("دهب", "جنوب سيناء", "s", null, listOf("GoBus")),
            normaliseBusPlaceName("سيشل امواج") to CityGovernorate("سيشل امواج", null, null, "مفيش مطابقة", listOf("GoBus")),
        )
        // Two-operator cities first, then one-operator ones; inside a group the order is the app's existing string
        // ordering (the same plain sortedBy the picker already uses), and the unlinked city never appears.
        assertEquals(listOf("الغردقة", "القاهرة", "أسوان", "دهب"), quickCities(table))
        assertEquals(listOf("الغردقة", "القاهرة"), quickCities(table, limit = 2))
        assertTrue(quickCities(table).none { it == "سيشل امواج" })
    }

    @Test
    fun quickPicksAreEmptyWhenTheTableHasNoGovernoratedCity() {
        val table = mapOf(
            normaliseBusPlaceName("سيشل امواج") to CityGovernorate("سيشل امواج", null, null, null),
        )
        assertTrue(quickCities(table).isEmpty())
    }

    @Test fun governorateQueryFindsChildCitiesAndEnglishStopAliases() {
        fun p(name: String, region: String? = null) = UnifiedBusPlace(normaliseBusPlaceName(name), name, null, emptyMap(), region?.let(::normaliseBusPlaceName), region)
        val places = listOf(p("سوهاج"), p("جرجا"), p("مكتب طهطا", "طهطا"), p("Girga Office"))
        val table = listOf("سوهاج", "جرجا", "طهطا").associate { normaliseBusPlaceName(it) to CityGovernorate(it, "سوهاج", "test", null) }
        val aliases = mapOf(normaliseBusPlaceName("Girga Office") to HighJetStop("Girga Office", "جرجا", "سوهاج", "test"))
        val index = buildGovernorateIndex(places, table, aliases)
        assertEquals(places.map { it.key }.toSet(), searchBusPickerPlaces(places, index, "سوهاج").map { it.key }.toSet())
        assertEquals(normaliseBusPlaceName("جرجا"), searchBusPickerPlaces(places, index, "جرجا").first().key)
        assertTrue(searchBusPickerPlaces(places, index, "جرجا").any { it.displayName == "Girga Office" })
    }
}
