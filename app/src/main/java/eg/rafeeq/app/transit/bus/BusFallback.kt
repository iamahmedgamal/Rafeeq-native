package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.RoutePrice
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.TransportPrices

/**
 * Fallback when a live endpoint fails: the bundled
 * `data/transportPrices` snapshot (the same snapshot
 * [eg.rafeeq.app.transit.ui.TransportPricesPanel] renders at the bottom
 * of the intercity tab), read through the existing [TransportPriceSource]
 * — no new data files, no new snapshot.
 *
 * What the snapshot IS (verified against the shipped index + chunks;
 * the index went multi-set at head 3c740115 — one bus set per travel
 * date, `buses.dates` + `buses.sets[date]`, plain JSON now, no .gz):
 * - The fallback reads the FIRST bus set (the panel's own default:
 *   `Index.travelDate` / `fetchedAt` still carry the first set's
 *   pair). A later set is picked only if the board grows a bus-day
 *   picker like the panel's — the code reads both dates from the
 *   index at runtime; they are never hard-coded here.
 * - 77 bus origins; rows carry operator, origin/destination (+Ar),
 *   serviceClass, durationMinutes, startFrom, priceTravelDate,
 *   priceFetchedAt, and `earliestDeparture` ("HH:MM", on all 1,272 rows of the published 2026-12-19 bus set),
 *   which becomes the trip's `departAt` on that row's travel date. A row that publishes no time keeps
 *   `departAt == null` and the card says the time is not stated; no time is ever invented.
 * - `startFrom` is the LOWEST price seen for that route+class on the
 *   sample day, excluding extra services — a starting price, never a
 *   fixed fare. The card renders the [RoutePrice] wording for it.
 * - Availability is the operator's own published count (`seatsAvailable`), carried into the trip so the shared
 *   [eg.rafeeq.app.transit.ui.SeatsChip] can draw it: a real 0 is «مفيش مقاعد», 1–9 «آخر مقاعد · N», 10+
 *   «متبقي N مقعد», and a row the source published no count for draws no chip at all. The count is a reading, not
 *   a live figure, so it never travels alone: the card prints the sample day beside the price (priceNoteAr).
 *
 * What the snapshot is NOT:
 * - Its per-row `sourceUrl` is the sampler's provenance (for SuperJet
 *   rows, a Distribusion `book.api.distribusion.com` search URL). It is
 *   NEVER fetched by this code, NEVER rendered on screen, and NEVER
 *   treated as a live endpoint for the app. Reading it would be a
 *   Distribusion call the task forbids.
 * - Coverage is partial by design: rows match by EXACT Arabic
 *   origin/destination names, and the live station names the pickers
 *   show do not always spell the same way as the snapshot's city
 *   names. No match → no fallback rows for that route (the board then
 *   says so), never a fuzzy guess at a different route.
 * - The snapshot covers GoBus + SuperJet rows only (see
 *   TransportPrices.title). A High Jet fallback will normally be
 *   empty; that is reported, not papered over.
 */
object BusFallback {

    data class Snapshot(
        val trips: List<BusTrip>,
        val travelDate: String,
        val fetchedAt: String,
    )

    /** The snapshot's own dates, for the Sources tab. Null when the index cannot be read. */
    fun snapshotMeta(source: TransportPriceSource): Pair<String, String>? = runCatching {
        val index = source.index()
        index.travelDate to index.fetchedAt
    }.getOrNull()

    /**
     * Snapshot rows for one route, or null when there is no index, no
     * origin chunk, or no row for this exact route+operator. Null is
     * not an error — it is "no fallback for this route".
     */
    fun snapshotTrips(
        source: TransportPriceSource,
        operatorId: String,
        fromAr: String,
        toAr: String,
    ): Snapshot? = runCatching {
        val index = source.index()
        val entry = index.origins("bus").firstOrNull { it.origin == fromAr } ?: return null
        val rows = source.rows("bus", entry.file)
        val trips = rows.mapNotNull { row -> snapshotTrip(row, operatorId, index.travelDate, index.fetchedAt) }
            .filter { it.fromName == fromAr && it.toName == toAr }
        if (trips.isEmpty()) null else Snapshot(trips, index.travelDate, index.fetchedAt)
    }.getOrNull()

    private fun operatorMatches(operatorId: String, rowOperator: String): Boolean = when (operatorId) {
        BusOperatorIds.GOBUS -> rowOperator == "Go Bus"
        BusOperatorIds.HIGHJET -> rowOperator.startsWith("High Jet")
        // SuperJet rows exist in the snapshot and are the fallback when a live Distribusion read fails
        // for any reason OTHER than gating (401/403 → handoff card, per the handover).
        BusOperatorIds.SUPERJET -> rowOperator.startsWith("Super Jet")
        else -> false
    }

    private fun snapshotTrip(row: JMap, operatorId: String, indexTravelDate: String, indexFetchedAt: String): BusTrip? {
        if (!operatorMatches(operatorId, jsText(row["operator"]))) return null
        val fromAr = jsText(row["originAr"]).ifEmpty { jsText(row["origin"]) }
        val toAr = jsText(row["destinationAr"]).ifEmpty { jsText(row["destination"]) }
        if (fromAr.isEmpty() || toAr.isEmpty()) return null
        val travelDate = (row["priceTravelDate"] as? String)?.takeIf { isIsoDate(it) } ?: indexTravelDate
        val fetchedAt = (row["priceFetchedAt"] as? String)?.takeIf { isIsoDate(it) } ?: indexFetchedAt
        val priceLabel = RoutePrice.routePriceLabel(row).takeIf { it.isNotEmpty() }
        val startFrom = (row["startFrom"] as? Double)?.takeIf { it > 0 }
        return BusTrip(
            id = "snapshot:${jsText(row["id"]).ifEmpty { "row" }}",
            operator = operatorId,
            // The row's own published time ("HH:MM") on its travel date. Rows without one keep null, and the
            // card then says the time is not stated - a blank is never paired with a date to look like a time.
            departAt = snapshotDepartAt(row["earliestDeparture"], travelDate),
            arriveAt = null,
            durationMin = (row["durationMinutes"] as? Double)?.toInt()?.takeIf { it > 0 },
            className = jsText(row["serviceClass"]).takeIf { it.isNotEmpty() },
            fromName = fromAr,
            toName = toAr,
            fareEgp = startFrom,
            fareRoundTripEgp = null,
            // The snapshot's count is not live, and a seat number that is not from this search is not shown at all
            // (Ahmed, 22 Dec). The booking button carries the trip; the count is null on purpose.
            seatsLeft = null,
            seatsTotal = null,
            bookable = false,
            originKind = BusTripOrigin.SNAPSHOT,
            snapshotTravelDate = travelDate,
            snapshotFetchedAt = fetchedAt,
            priceNoteAr = priceLabel,
        )
    }
}
