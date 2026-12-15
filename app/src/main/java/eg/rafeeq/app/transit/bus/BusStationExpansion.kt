package eg.rafeeq.app.transit.bus

/**
 * City -> company stations (Muse's decision, 2026-12-15, on the GoBus live board).
 *
 * The picker lists CITIES («القاهرة», «الإسكندرية») — that list stays exactly as it is. The companies,
 * however, sell from STATIONS: GoBus's search takes station codes (8 = عبد المنعم رياض / التحرير,
 * 64 = سيدي جابر), and a city name answers an empty list, never a trip. So a city pick is expanded here
 * to the company's own stations inside that city and every station pair is asked; only after all of them
 * answer empty may the screen say there are no trips.
 *
 * Two rules, both measured:
 * 1. The company's own place wins when it publishes the picked name (a station pick stays one station).
 * 2. Otherwise the picked name is treated as a city and matched against the company's own region field
 *    («TripRegion_NameA» for GoBus). Nothing fuzzier than the same normalisation the picker already uses
 *    ([normaliseBusPlaceName]): «الإسكندرية» and «الاسكندرية» are the same city, «الترجمان» is not
 *    «القاهرة».
 *
 * An empty result is "this company publishes no station under that name" — the same honest no-match the
 * board already reports, never "no service".
 */
object BusStationExpansion {

    /** How many of one company's stations inside one city may be tried. */
    const val MAX_STATIONS = 6

    /**
     * The company's own places for one end of the trip. [operatorPlaces] is the FULL list the company
     * published (not just the picked entry's), because a city entry carries no company place at all.
     */
    fun stationsFor(
        picked: UnifiedBusPlace,
        operatorId: String,
        operatorPlaces: List<BusPlace>,
        departure: Boolean,
        cap: Int = MAX_STATIONS,
    ): List<BusPlace> {
        val own = picked.placesFor(operatorId).filter { if (departure) it.sellsFrom else it.sellsTo }
        if (own.isNotEmpty()) return own.take(cap)
        val key = picked.key
        if (key.isEmpty()) return emptyList()
        return operatorPlaces
            .filter { if (departure) it.sellsFrom else it.sellsTo }
            .filter { place ->
                val region = place.region?.let { normaliseBusPlaceName(it) }
                !region.isNullOrEmpty() && region == key
            }
            .distinctBy { it.id }
            .take(cap)
    }

    /**
     * The station pairs to ask for one unified route, after expansion. Same shape and same cap rule as
     * [busPlacePairs]; empty means this company publishes no station under either picked name.
     */
    fun pairs(
        from: UnifiedBusPlace,
        to: UnifiedBusPlace,
        operatorId: String,
        operatorPlaces: List<BusPlace>,
        cap: Int = 6,
    ): List<Pair<BusPlace, BusPlace>> {
        val froms = stationsFor(from, operatorId, operatorPlaces, departure = true)
        val tos = stationsFor(to, operatorId, operatorPlaces, departure = false)
        if (froms.isEmpty() || tos.isEmpty()) return emptyList()
        val out = ArrayList<Pair<BusPlace, BusPlace>>()
        for (f in froms) {
            for (t in tos) {
                if (f.id == t.id) continue
                out += f to t
                if (out.size >= cap) return out
            }
        }
        return out
    }
}
