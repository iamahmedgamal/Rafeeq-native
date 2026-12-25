package eg.rafeeq.app.transit.bus

/**
 * «من» و«إلى» بالمحافظة والمدينة، مش بكتابة اسم محطة (Ahmed, 19 Dec): the two levels the picker needs above the
 * station list, built from the places the operators published and the city→governorate table.
 *
 * The table is one row per city, each with its own source (OSM, ODbL, read 2026-12-19) — see
 * `assets/data/cityGovernorates.json`. High Jet publishes its stops in English only; its own branches page names
 * them in Arabic and groups them by governorate, so `assets/data/highjetStops.json` carries that mapping with its
 * source. Nothing here guesses a governorate: a city with no row lands in [GovernorateIndex.unlinked] and is shown
 * as such, because a place that disappears from the picker is a trip the rider can no longer find.
 *
 * Pure: parsed JSON in, groups out, no Compose and no network, so the rules are unit-tested on the JVM.
 */
data class CityEntry(val city: String, val placeKeys: List<String>)

data class GovernorateEntry(val governorate: String, val cities: List<CityEntry>)

data class GovernorateIndex(
    val governorates: List<GovernorateEntry>,
    /** Cities no published source places in a governorate. Shown in their own section, never dropped. */
    val unlinked: List<CityEntry>,
) {
    fun citiesOf(governorate: String): List<CityEntry> =
        governorates.firstOrNull { it.governorate == governorate }?.cities.orEmpty()

    fun cityNames(): List<String> = governorates.flatMap { g -> g.cities.map { it.city } } + unlinked.map { it.city }

    /** Every place key the index holds, grouped or unlinked — the invariant is that this is all of them. */
    fun allPlaceKeys(): Set<String> =
        governorates.flatMap { g -> g.cities.flatMap { it.placeKeys } }.toSet() + unlinked.flatMap { it.placeKeys }
}

/** One row of the city→governorate table, keyed by the normalised city name the operators use. */
data class CityGovernorate(
    val city: String,
    val governorate: String?,
    val source: String?,
    val caveat: String?,
    /** The operators that publish this city's name. Empty when the row does not say. */
    val operators: List<String> = emptyList(),
)

/** Rows of `cityGovernorates.json`, normalised city name in, the row out. A row without a governorate stays out. */
fun cityGovernorateTable(root: Map<String, Any?>?): Map<String, CityGovernorate> {
    val rows = (root?.get("rows") as? List<*>) ?: return emptyMap()
    val out = LinkedHashMap<String, CityGovernorate>()
    for (raw in rows) {
        val row = raw as? Map<*, *> ?: continue
        val city = (row["city"] as? String)?.trim().orEmpty()
        if (city.isEmpty()) continue
        val gov = (row["governorate"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val key = normaliseBusPlaceName(city)
        if (key.isEmpty() || key in out) continue
        out[key] = CityGovernorate(
            city = city,
            governorate = gov,
            source = (row["source"] as? String)?.takeIf { it.isNotBlank() },
            caveat = (row["caveat"] as? String)?.takeIf { it.isNotBlank() },
            operators = (row["operators"] as? List<*>)?.filterIsInstance<String>().orEmpty(),
        )
    }
    return out
}

/** One High Jet stop as the operator's own branches page names it. */
data class HighJetStop(val apiName: String, val nameAr: String, val governorate: String, val source: String?)

/** Rows of `highjetStops.json`, keyed by the normalised English name the API returns. */
fun highJetStopTable(root: Map<String, Any?>?): Map<String, HighJetStop> {
    val rows = (root?.get("rows") as? List<*>) ?: return emptyMap()
    val out = LinkedHashMap<String, HighJetStop>()
    for (raw in rows) {
        val row = raw as? Map<*, *> ?: continue
        val apiName = (row["apiName"] as? String)?.trim().orEmpty()
        val nameAr = (row["nameAr"] as? String)?.trim().orEmpty()
        val gov = (row["governorate"] as? String)?.trim().orEmpty()
        if (apiName.isEmpty() || nameAr.isEmpty() || gov.isEmpty()) continue
        val key = normaliseBusPlaceName(apiName)
        if (key.isEmpty() || key in out) continue
        out[key] = HighJetStop(apiName, nameAr, gov, (row["source"] as? String)?.takeIf { it.isNotBlank() })
    }
    return out
}

/**
 * The two levels above the station list.
 *
 * A place's city is the operator's own region («TripRegion_Name» for GoBus, the city for a Super Jet station);
 * a place that IS a city uses its own name. A High Jet stop has no region at all, so its city comes from the
 * operator's published Arabic name. Everything else is [GovernorateIndex.unlinked] — including a city whose row
 * carries no governorate, like «سيشل امواج».
 *
 * Governorates and cities are sorted by their own names for a stable list; the stations inside keep the order the
 * caller merged them in, so nothing here reorders what the board shows.
 */
fun buildGovernorateIndex(
    places: List<UnifiedBusPlace>,
    cityTable: Map<String, CityGovernorate>,
    highJetStops: Map<String, HighJetStop> = emptyMap(),
): GovernorateIndex {
    val grouped = LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>()
    val unlinked = LinkedHashMap<String, MutableList<String>>()

    for (place in places) {
        val stop = highJetStops[normaliseBusPlaceName(place.displayName)]
        val city = place.regionName?.trim()?.takeIf { it.isNotEmpty() }
            ?: stop?.nameAr
            ?: place.displayName.trim()
        val governorate = stop?.governorate
            ?: cityTable[normaliseBusPlaceName(city)]?.governorate
        if (governorate.isNullOrEmpty()) {
            unlinked.getOrPut(city) { ArrayList() } += place.key
        } else {
            grouped.getOrPut(governorate) { LinkedHashMap() }.getOrPut(city) { ArrayList() } += place.key
        }
    }

    val governorates = grouped.entries
        .map { (gov, cities) ->
            GovernorateEntry(
                governorate = gov,
                cities = cities.entries
                    .map { (city, keys) -> CityEntry(city, keys.toList()) }
                    .sortedBy { it.city },
            )
        }
        .sortedBy { it.governorate }

    return GovernorateIndex(
        governorates = governorates,
        unlinked = unlinked.entries.map { (city, keys) -> CityEntry(city, keys.toList()) }.sortedBy { it.city },
    )
}

/** Search verified city/governorate aliases as well as terminal names. Exact station names rank first. */
fun searchBusPickerPlaces(places: List<UnifiedBusPlace>, index: GovernorateIndex, query: String, governorate: String? = null): List<UnifiedBusPlace> {
    val q = normaliseBusPlaceName(query)
    val scope = governorate?.let { index.citiesOf(it).flatMap { city -> city.placeKeys }.toSet() }
    val candidates = if (scope == null) places else places.filter { it.key in scope }
    if (q.isBlank()) return candidates
    val aliases = index.governorates.flatMap { gov -> gov.cities.filter { city ->
        normaliseBusPlaceName(gov.governorate).contains(q) || normaliseBusPlaceName(city.city).contains(q)
    }.flatMap { it.placeKeys } }.toSet()
    return candidates.filter { place -> place.key.contains(q) || place.nameEn?.let(::normaliseBusPlaceName)?.contains(q) == true ||
        place.regionName?.let(::normaliseBusPlaceName)?.contains(q) == true || place.key in aliases }
        .sortedBy { if (it.key == q) 0 else 1 }
}

/**
 * The quick picks a screen may offer above a city field: the cities the operators actually sell, the ones more than
 * one operator publishes first, then by name. **No city name is written in code** — the list is the table, so a city
 * joins or leaves it by changing data, not a screen (Ahmed, 19 Dec: his example «جرجا» was an example, not the goal).
 */
fun quickCities(table: Map<String, CityGovernorate>, limit: Int = 4): List<String> =
    table.values
        .filter { it.city.isNotBlank() && !it.governorate.isNullOrBlank() }
        .sortedWith(compareByDescending<CityGovernorate> { it.operators.size }.thenBy { it.city })
        .map { it.city }
        .distinct()
        .take(limit)
