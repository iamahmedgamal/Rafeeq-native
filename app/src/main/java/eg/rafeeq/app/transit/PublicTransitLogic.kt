package eg.rafeeq.app.transit

/**
 * Pure logic for the public-transport catalog («النقل العام») and the
 * microbus stands («الميكروباصات والمواقف»).
 *
 * Data provenance: every name, route number, fare and coordinate shown by
 * the UI comes from the bundled catalog exported from legacy
 * `src/data/transit.js` (PUBLIC_BUSES / MICROBUS_HUBS / GIZA_YARDS).
 * Nothing here invents a value:
 *  - place matching is exact after [Catalog.searchKey] normalisation —
 *    never fuzzy, so a wrong-place match cannot happen silently;
 *  - a fare prints only with its source and date beside it
 *    ([FareDisplayLogic], legacy dated-source policy); no source or no
 *    date means the label says unverified/unpublished, never a number;
 *  - stand routes are the row's own `routes` strings, one row each.
 *    The hub-level fare blob is NOT parsed per route: the data does not
 *    map amounts to destinations, and guessing that mapping would print
 *    prices nobody verified.
 */
object PublicTransitLogic {

    /** Kind filter values used by the chips. */
    const val KIND_ALL = "all"
    const val KIND_MINIBUS = "minibus"
    const val KIND_REGULAR = "regular"


    private fun str(row: JMap, key: String): String = T.trim(T.strOr(row[key]))

    /** Minibus rows are the ones legacy data types/names «ميني باص». */
    fun isMinibus(row: JMap): Boolean =
        Catalog.searchKey(row["type"]).contains("ميني باص") ||
            Catalog.searchKey(row["no"]).contains("ميني باص")

    fun matchesKind(row: JMap, kind: String): Boolean = when (kind) {
        KIND_MINIBUS -> isMinibus(row)
        KIND_REGULAR -> !isMinibus(row)
        else -> true
    }

    /** Stops of a route string, in order, blanks dropped. */
    fun routeStops(route: String?): List<String> {
        // The bundled catalog uses arrows, spaced hyphens and en/em dashes, sometimes mixed in one line.
        // Keep qualifiers in parentheses intact (a gate list is not a series of independently verified stops).
        val raw = T.trim(route ?: "")
        val out = mutableListOf<String>()
        val part = StringBuilder()
        var brackets = 0
        fun flush() {
            T.trim(part.toString()).takeIf { it.isNotEmpty() }?.let(out::add)
            part.setLength(0)
        }
        raw.forEachIndexed { i, c ->
            val dash = c in "–−—" || c == '-' &&
                (raw.getOrNull(i - 1)?.isWhitespace() == true || raw.getOrNull(i + 1)?.isWhitespace() == true)
            if (brackets == 0 && (dash || c in "←→")) flush() else {
                part.append(c)
                if (c == '(') brackets++ else if (c == ')' && brackets > 0) brackets--
            }
        }
        flush()
        return out
    }

    /**
     * Every place a rider can pick in the from/to finder: row endpoints
     * plus every stop named in the route text. De-duplicated by normalised
     * key (first spelling wins), sorted with an Arabic collator.
     */
    fun finderPlaces(buses: List<JMap>): List<String> {
        val byKey = LinkedHashMap<String, String>()
        fun add(name: String) {
            val clean = T.trim(name)
            if (clean.isEmpty()) return
            val key = Catalog.searchKey(clean)
            if (key.isNotEmpty() && key !in byKey) byKey[key] = clean
        }
        for (row in buses) {
            add(str(row, "from"))
            add(str(row, "to"))
            routeStops(str(row, "route")).forEach(::add)
        }
        val collator = java.text.Collator.getInstance(java.util.Locale("ar"))
        collator.strength = java.text.Collator.TERTIARY
        return byKey.values.sortedWith { a, b -> collator.compare(a, b) }
    }

    /**
     * Exact-normalised place match against a row's endpoints and stops.
     * Returns the stop index of [place] in travel order, or -1. Endpoints
     * count even when the route text omits them (from = before the first
     * stop, to = after the last), so direction checks stay honest.
     */
    fun placeIndex(row: JMap, place: String): Int {
        val key = Catalog.searchKey(place)
        if (key.isEmpty()) return -1
        val stops = routeStops(str(row, "route"))
        val inStops = stops.indexOfFirst { Catalog.searchKey(it) == key }
        if (inStops >= 0) return inStops
        if (Catalog.searchKey(row["from"]) == key) return -1
        if (Catalog.searchKey(row["to"]) == key) return stops.size
        return Int.MIN_VALUE
    }

    private fun serves(row: JMap, place: String): Boolean = placeIndex(row, place) != Int.MIN_VALUE

    /**
     * From/to finder: a row matches when it serves both places in travel
     * order (boarding index strictly before alighting index). One side
     * empty matches on the other side alone; both empty matches all.
     */
    fun matchesFinder(row: JMap, from: String, to: String): Boolean {
        val hasFrom = T.trim(from).isNotEmpty()
        val hasTo = T.trim(to).isNotEmpty()
        if (!hasFrom && !hasTo) return true
        if (hasFrom && !hasTo) return serves(row, from)
        if (!hasFrom && hasTo) return serves(row, to)
        val a = placeIndex(row, from)
        val b = placeIndex(row, to)
        if (a == Int.MIN_VALUE || b == Int.MIN_VALUE) return false
        return a < b
    }

    /** Full public-catalog filter: free text + kind chips + from/to finder. */
    fun filterPublic(buses: List<JMap>, query: String, kind: String, from: String, to: String): List<Int> {
        val needle = Catalog.searchKey(query)
        return buses.mapIndexedNotNull { i, row ->
            if (!matchesKind(row, kind)) return@mapIndexedNotNull null
            if (!matchesFinder(row, from, to)) return@mapIndexedNotNull null
            if (needle.isNotEmpty()) {
                val haystack = Catalog.searchKey(
                    "${str(row, "no")} ${str(row, "type")} ${str(row, "from")} ${str(row, "to")} ${str(row, "route")}",
                )
                if (!haystack.contains(needle)) return@mapIndexedNotNull null
            }
            i
        }
    }

    /**
     * Fare label under the dated-source policy ([FareDisplayLogic]):
     * the amount when it carries source + date, otherwise an explicit
     * unverified/unpublished label. The amount must always render with
     * [FareDisplayLogic.Display.sourceLine] beside it.
     */
    fun fareLabel(row: JMap): String = FareDisplayLogic.publicFare(row).label

    /** True only for a staff-reviewed fare (`fareVerifiedAt`). */
    fun fareIsVerified(row: JMap): Boolean =
        FareDisplayLogic.publicFare(row).state == FareDisplayLogic.State.VERIFIED

    /** A stand's departing routes: its own strings, trimmed, de-duplicated. */
    fun standRoutes(hub: JMap): List<String> {
        val raw = (hub["routes"] as? List<*>) ?: (hub["lines"] as? List<*>) ?: emptyList<Any?>()
        val seen = HashSet<String>()
        return raw.filterIsInstance<String>()
            .map { T.trim(it) }
            .filter { it.isNotEmpty() && seen.add(Catalog.searchKey(it)) }
    }

    /** Cities present in the stands data, «الكل» first. */
    fun standCities(hubs: List<JMap>): List<String> {
        val cities = LinkedHashSet<String>()
        for (hub in hubs) {
            val city = str(hub, "city")
            if (city.isNotEmpty()) cities.add(city)
        }
        return listOf("الكل") + cities.toList()
    }

    /** Google Maps name-search URL — used where no verified pin exists. */
    fun mapsSearchUrl(query: String): String =
        "https://www.google.com/maps/search/?api=1&query=" +
            java.net.URLEncoder.encode(query, "UTF-8")
}
