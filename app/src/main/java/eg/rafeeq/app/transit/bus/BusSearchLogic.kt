package eg.rafeeq.app.transit.bus

/**
 * All-companies search logic for the intercity board (Ahmed 2026-12-11:
 * «سوبر جيت» section, companies = الكل / GoBus / SuperJet / …, same pattern
 * as trains). Pure logic, no Compose and no network, so it is unit-testable.
 *
 * The hard part is places: every operator publishes its OWN station list
 * with its OWN ids and spellings (GoBus stations under regions, High Jet
 * stops, SuperJet/BlueBus cities). A unified picker entry therefore groups
 * the per-operator places whose NORMALISED names are identical — nothing
 * fuzzier. A station named «القاهرة - الترجمان» stays its own entry and
 * only its own company is asked about it; the picker labels each entry
 * with the companies that actually serve it, so coverage is never implied
 * where it does not exist. Matching two different names into one place
 * would risk sending a rider to the wrong station, so it is not done.
 *
 * Truth rules are untouched: merging boards never invents a trip, a price
 * or a seat count. SuperJet availability still carries no count (see
 * [BusTrip.availability]); a company with no matching place is reported
 * as exactly that, never as "no service".
 */

/** Arabic/English name normalisation — same rules as EnrStations.normalise (trains). */
fun normaliseBusPlaceName(value: String): String = value
    .replace(Regex("[ً-ٰٟـ]"), "")
    .replace(Regex("[أإآٱ]"), "ا")
    .replace("ى", "ي")
    .replace("ة", "ه")
    .replace(Regex("[٠-٩۰-۹]")) { (it.value[0].code - if (it.value[0] < '۰') 0x660 else 0x6f0).toString() }
    .replace(Regex("\\s+"), " ")
    .trim()
    .lowercase()

/**
 * One picker entry: every operator place whose normalised name is [key].
 * [displayName] is the first operator's own spelling in the order the
 * places were merged (the ViewModel merges in BusOperators.ALL order).
 */
data class UnifiedBusPlace(
    val key: String,
    val displayName: String,
    val nameEn: String?,
    val byOperator: Map<String, List<BusPlace>>,
    /**
     * The city this entry sits in, when the operators publish it as a STATION: GoBus groups its stations
     * under «TripRegion_NameA» («القاهرة», «الإسكندرية» …). Null for a city entry and for High Jet stops,
     * which publish no region at all. Normalised with [normaliseBusPlaceName], so a spelling difference
     * between a station's region and a city row does not split them.
     */
    val regionKey: String? = null,
    /** The operators' own spelling of [regionKey], for the picker's «محطة في …» caption. */
    val regionName: String? = null,
) {
    fun placesFor(operatorId: String): List<BusPlace> = byOperator[operatorId].orEmpty()
    fun operatorIds(): Set<String> = byOperator.keys
    /**
     * True when this entry is a city the operators sell between, not a station inside one: a city row
     * carries a Distribusion city code (EGCAI…) and belongs to no region. Everything else — a GoBus
     * station, a High Jet stop — is a station and is listed under its city, never above it.
     */
    val isCity: Boolean
        get() = regionKey == null && byOperator.values.any { places -> places.any { it.cityCode != null || it.id.startsWith("sj-city:") || it.region?.let(::normaliseBusPlaceName) == key } }
    /** True when at least one serving operator sells departures from here. */
    val sellsFrom: Boolean get() = byOperator.values.any { places -> places.any { it.sellsFrom } }
    /** True when at least one serving operator sells arrivals to here. */
    val sellsTo: Boolean get() = byOperator.values.any { places -> places.any { it.sellsTo } }
    /** First verified coordinate any serving operator publishes for this place, if any. */
    fun coordinates(): Pair<Double, Double>? =
        byOperator.values.flatten().firstNotNullOfOrNull { place ->
            val lat = place.latitude
            val lng = place.longitude
            if (lat != null && lng != null) lat to lng else null
        }
}

/**
 * Groups per-operator places into unified picker entries by normalised
 * name. Iteration order of [placesByOperator] decides the display
 * spelling; entries come back sorted by display name for a stable picker.
 * Places with a blank normalised name are dropped — they cannot be
 * searched or matched honestly.
 */
fun mergeBusPlaces(placesByOperator: Map<String, List<BusPlace>>): List<UnifiedBusPlace> {
    val grouped = LinkedHashMap<String, MutableMap<String, MutableList<BusPlace>>>()
    val displayNames = HashMap<String, String>()
    val englishNames = HashMap<String, String>()
    val regionKeys = HashMap<String, String>()
    val regionNames = HashMap<String, String>()
    for ((operatorId, places) in placesByOperator) {
        for (place in places) {
            val key = normaliseBusPlaceName(place.name)
            if (key.isEmpty()) continue
            grouped.getOrPut(key) { LinkedHashMap() }
                .getOrPut(operatorId) { ArrayList() } += place
            if (key !in displayNames) displayNames[key] = place.name
            val en = place.nameEn?.takeIf { it.isNotBlank() }
            if (en != null && key !in englishNames) englishNames[key] = en
            val region = place.region?.takeIf { it.isNotBlank() }
            val regionKey = region?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() }
            if (regionKey != null && regionKey !in regionKeys) {
                regionKeys[key] = regionKey
                regionNames[key] = region!!
            }
        }
    }
    // Each published region is selectable as a city, backed by real station ids.
    for ((operatorId, places) in placesByOperator) for (place in places) {
        val region = place.region?.takeIf { it.isNotBlank() } ?: continue
        val key = normaliseBusPlaceName(region)
        if (key.isBlank()) continue
        val list = grouped.getOrPut(key) { LinkedHashMap() }.getOrPut(operatorId) { ArrayList() }
        if (list.none { it.id == place.id }) list += place
        displayNames.putIfAbsent(key, region)
        regionKeys.remove(key)
        regionNames.remove(key)
    }
    return grouped.entries
        .map { (key, byOperator) ->
            UnifiedBusPlace(
                key = key,
                displayName = displayNames[key] ?: key,
                nameEn = englishNames[key],
                byOperator = byOperator.mapValues { it.value.toList() },
                regionKey = regionKeys[key],
                regionName = regionNames[key],
            )
        }
        // Cities first, always: the picker opens on the names a person knows («القاهرة», «الإسكندرية»).
        // A company's own stations follow, grouped under the city they sit in, so «ahmed helmi» can no
        // longer sort above «القاهرة» just because Latin sorts before Arabic. Search order is untouched —
        // this is only the order the unfiltered list is built in.
        .sortedWith(
            compareBy<UnifiedBusPlace>(
                { if (it.isCity) 0 else 1 },
                // A stop that publishes no region at all cannot be grouped under a city, so it goes last.
                { it.regionKey ?: "\uFFFF" },
                { it.displayName },
            ),
        )
}

/**
 * The (from, to) operator-place pairs one company must be asked about for
 * a unified route, direction flags respected, same-place pairs excluded,
 * capped at [cap] so a city with many stations cannot fan out into an
 * unbounded number of live reads. Empty = this company does not serve
 * the route under these names (reported as such, never as no-service).
 */
fun busPlacePairs(
    from: UnifiedBusPlace,
    to: UnifiedBusPlace,
    operatorId: String,
    cap: Int = 6,
): List<Pair<BusPlace, BusPlace>> {
    val fromPlaces = from.placesFor(operatorId).filter { it.sellsFrom }
    val toPlaces = to.placesFor(operatorId).filter { it.sellsTo }
    val pairs = ArrayList<Pair<BusPlace, BusPlace>>()
    for (f in fromPlaces) {
        for (t in toPlaces) {
            if (f.id == t.id) continue
            pairs += f to t
            if (pairs.size >= cap) return pairs
        }
    }
    return pairs
}

/** Minutes-of-day for a bus wall-clock departure ("yyyy-MM-ddTHH:mm:ss"), or null when unparseable. */
fun busDepartMinutesOfDay(departAt: String?): Int? {
    if (departAt == null || departAt.length < 16) return null
    val hour = departAt.substring(11, 13).toIntOrNull() ?: return null
    val minute = departAt.substring(14, 16).toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

/**
 * Trips departing at/after [afterMinutes] (wall clock). Null filter =
 * all trips. A trip whose departure cannot be parsed (snapshot rows
 * carry no time at all) is KEPT — same rule as trains: an unreadable
 * time is not evidence the bus leaves earlier.
 */
fun filterBusTripsByDepartAfter(trips: List<BusTrip>, afterMinutes: Int?): List<BusTrip> {
    if (afterMinutes == null) return trips
    return trips.filter { trip ->
        val dep = busDepartMinutesOfDay(trip.departAt)
        dep == null || dep >= afterMinutes
    }
}

/**
 * The board's departure index over [trips] — the rule itself lives in [BusDepartureIndex], which carries no model
 * and no Android, so it is unit-tested on its own.
 */
fun busDepartureHours(trips: List<BusTrip>): List<BusDepartureHour> = BusDepartureIndex.hours(trips.map { it.departAt })

/** Trips that leave in [hour] (wall clock). Timeless rows never match an hour. */
fun busTripsInHour(trips: List<BusTrip>, hour: Int): List<BusTrip> {
    val at = BusDepartureIndex.positionsInHour(trips.map { it.departAt }, hour)
    return at.map { trips[it] }
}

/** Rows the board cannot place on a clock at all — never hidden, never given a made-up hour. */
fun busTimelessCount(trips: List<BusTrip>): Int = BusDepartureIndex.timeless(trips.map { it.departAt })

/** A fresh operator-confirmed bookable trip only; missing count needs an explicit sold-out=false verdict. */
fun busTripConfirmedAvailable(trip: BusTrip, readAt: java.time.Instant, now: java.time.Instant): Boolean =
    trip.originKind == BusTripOrigin.LIVE && trip.bookable && !readAt.isAfter(now) &&
        now.isBefore(readAt.plusSeconds(120)) && (trip.seatsLeft?.let { it > 0 && trip.bookedOut != true }
            ?: (trip.bookedOut == false))

/** Departure order, timeless rows last, then cheapest first. Never reorders equal keys unstably. */
fun sortBusTrips(trips: List<BusTrip>): List<BusTrip> =
    trips.sortedWith(
        compareBy<BusTrip> { it.departAt == null }
            .thenBy { it.departAt ?: "" }
            .thenBy { it.fareEgp == null }
            .thenBy { it.fareEgp ?: Double.MAX_VALUE },
    )

/**
 * Merges the per-pair boards of ONE operator into the single board the
 * screen shows for that company. Live answers win over snapshot, which
 * wins over handoff/unavailable; live trips from several station pairs
 * are de-duplicated by trip id and sorted. An all-empty live merge stays
 * an empty LIVE board — "no trips that day", never sold out.
 */
fun mergeOperatorBoards(operatorId: String, boards: List<BusBoardState>): BusBoardState {
    val live = boards.filterIsInstance<BusBoardState.Live>()
    if (live.isNotEmpty()) {
        val trips = sortBusTrips(live.flatMap { it.trips }.distinctBy { it.id })
        val first = live.first()
        return BusBoardState.Live(trips, operatorId, live.minOf { it.readAt }, first.bookUrl,
            partial = boards.any { it !is BusBoardState.Live } || boards.size >= 6)
    }
    boards.filterIsInstance<BusBoardState.Snapshot>().firstOrNull()?.let { return it }
    boards.filterIsInstance<BusBoardState.Handoff>().firstOrNull()?.let { return it }
    boards.filterIsInstance<BusBoardState.Unavailable>().firstOrNull()?.let { return it }
    return BusBoardState.Unavailable(operatorId, "الموقع ما ردّش. جرّب تاني، أو احجز من موقع الشركة.", "")
}
