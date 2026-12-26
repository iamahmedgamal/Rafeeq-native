package eg.rafeeq.app.transit.bus

/**
 * Distribusion white-label search normalizer (SuperJet + Blue Bus).
 *
 * Shape verified LIVE by a direct read on 2026-12-10 ~00:40 EET
 * (travel date 2026-12-11, no auth, no key):
 * - SuperJet Cairo→Hurghada: 6 connections; BlueBus Cairo→Hurghada:
 *   9 connections, total_seats_left 35–43 — both exactly as the
 *   research handover stated.
 * - `data[]` of type "connections": attributes carry `duration`
 *   (SECONDS), `departure_time` / `arrival_time` ("yyyy-MM-ddTHH:mm",
 *   local, no seconds, no zone), `cheapest_total_adult_price` (MINOR
 *   units — piastres — divide by 100), `cheapest_fare_class_code`
 *   ("FARE-1" …), `booked_out`, `total_seats_left` (Int or null).
 *   Relationships carry `departure_station` / `arrival_station`
 *   (`{data:{id, type:"stations"}}`) and `fares[]`.
 * - `included[]` carries the full station records (`type:"stations"`:
 *   attributes `code`, `name`, `street_and_number`, `latitude`,
 *   `longitude`, `time_zone`, `zip_code`; relationship `city`),
 *   `type:"cities"` (`code`, `name`), and `type:"fare_classes"`
 *   (`code`, `name` — "5 stars", "Royal Stars", "VIP" for SuperJet).
 *   Names and addresses come ONLY from `included[]` — never hard-coded.
 *
 * Availability rules (handover, applied as-is):
 * - `booked_out == true` → sold out. A trip missing from the answer
 *   is uncertain, never sold out.
 * - BlueBus: show the exact count from `total_seats_left`.
 * - SuperJet: `total_seats_left` is ALWAYS null — show "available"
 *   from `booked_out == false` and NEVER invent a count. Note the
 *   included `fares[]` records DO carry a per-fare `seats_left`
 *   (e.g. 42) — that is a per-fare-class number, NOT the connection's
 *   remaining seats, and it is deliberately never read here. (For
 *   BlueBus the connection total happens to equal the sum of its fare
 *   seats — the code still reads the connection total only, never a
 *   sum it computed itself.)
 * - No per-seat map exists on the public surface (seat choice lives
 *   inside checkout), so no seat map is built for these two operators.
 * - The `/api/connections/vacancy` check is NOT called: it is
 *   route-level only (departureTime is ignored), so presenting it as
 *   a per-trip verification would mislead. The connection answer
 *   itself is the availability signal.
 * - Prices are minor units: 48552 → 485.52 EGP. A fare must be a
 *   positive integer in minor units or it is null — never 0, never
 *   rounded into existence.
 */

object DistribusionNormalizers {

    private data class StationInfo(
        val code: String,
        val name: String,
        val address: String?,
        val latitude: Double?,
        val longitude: Double?,
        val cityId: String?,
    )

    /** "2026-12-11T00:40" → "2026-12-11T00:40:00"; longer strings pass through; anything else is null. */
    private fun withSeconds(v: String?): String? {
        if (v == null) return null
        if (v.length == 16 && Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}$").matches(v)) return "$v:00"
        if (v.length == 19 && Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$").matches(v)) return v
        return null
    }

    /** relationships[key].data.id — "" when the link is absent (a station the answer did not include). */
    private fun relId(obj: Map<String, Any?>?, key: String): String {
        val rels = asMap(obj?.get("relationships")) ?: return ""
        val data = asMap(asMap(rels[key])?.get("data")) ?: return ""
        return jsText(data["id"])
    }

    private fun stationById(payload: Any?): Map<String, StationInfo> {
        val included = asList(asMap(payload)?.get("included")) ?: return emptyMap()
        val out = LinkedHashMap<String, StationInfo>()
        for (raw in included) {
            val rec = asMap(raw) ?: continue
            if (jsText(rec["type"]) != "stations") continue
            val id = jsText(rec["id"])
            if (id.isEmpty()) continue
            val attrs = asMap(rec["attributes"]) ?: continue
            val lat = (attrs["latitude"] as? Double)?.takeIf { it.isFinite() }
            val lng = (attrs["longitude"] as? Double)?.takeIf { it.isFinite() }
            val cityId = relId(rec, "city")
            out[id] = StationInfo(
                code = jsText(attrs["code"]).ifEmpty { id },
                name = jsText(attrs["name"]),
                address = jsText(attrs["street_and_number"]).takeIf { it.isNotEmpty() },
                latitude = lat,
                longitude = lng,
                cityId = cityId.takeIf { it.isNotEmpty() },
            )
        }
        return out
    }

    private fun fareClassNameByCode(payload: Any?): Map<String, String> {
        val included = asList(asMap(payload)?.get("included")) ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (raw in included) {
            val rec = asMap(raw) ?: continue
            if (jsText(rec["type"]) != "fare_classes") continue
            val attrs = asMap(rec["attributes"]) ?: continue
            val code = jsText(attrs["code"])
            val name = jsText(attrs["name"])
            if (code.isNotEmpty() && name.isNotEmpty()) out[code] = name
        }
        return out
    }

    /**
     * Connections for one city pair + date. Only the asked-for day
     * survives (checked on the connection's own departure_time), and a
     * connection with no usable departure time is dropped rather than
     * printed at a made-up hour.
     */
    fun normalizeDistribusionTrips(payload: Any?, operator: String, date: String): List<BusTrip> {
        val rows = asList(asMap(payload)?.get("data")) ?: return emptyList()
        if (!isIsoDate(date)) return emptyList()
        val stations = stationById(payload)
        val fareNames = fareClassNameByCode(payload)
        val useTotalSeats = operator == BusOperatorIds.BLUEBUS // SuperJet: always null — never a count, ever
        val trips = ArrayList<BusTrip>()
        for (raw in rows) {
            val conn = asMap(raw) ?: continue
            if (jsText(conn["type"]) != "connections") continue
            val attrs = asMap(conn["attributes"]) ?: continue
            val departAt = withSeconds(jsText(attrs["departure_time"]).takeIf { it.isNotEmpty() }) ?: continue
            if (!departAt.startsWith(date)) continue
            val arriveAt = withSeconds(jsText(attrs["arrival_time"]).takeIf { it.isNotEmpty() })
            val durationSec = safeInt(attrs["duration"])?.takeIf { it > 0 }
            val durationMin = minutesBetween(departAt, arriveAt)
                ?: durationSec?.let { if (it % 60 == 0) it / 60 else null }
            val priceMinor = safeLong(attrs["cheapest_total_adult_price"])?.takeIf { it > 0 }
            val fareCode = jsText(attrs["cheapest_fare_class_code"]).takeIf { it.isNotEmpty() }
            // Missing or malformed status is not the operator explicitly reporting availability.
            val bookedOut = attrs["booked_out"] as? Boolean
            val seats = if (useTotalSeats) seatsOrNull(attrs["total_seats_left"]) else null
            val depStationId = relId(conn, "departure_station")
            val arrStationId = relId(conn, "arrival_station")
            val depStation = stations[depStationId]
            val arrStation = stations[arrStationId]
            trips += BusTrip(
                id = "$operator:${jsText(conn["id"])}",
                operator = operator,
                departAt = departAt,
                arriveAt = arriveAt,
                durationMin = durationMin,
                // The operator's own fare-class name ("5 stars", "Royal Stars", "VIP") — never guessed.
                className = fareCode?.let { fareNames[it] },
                fromName = depStation?.name?.takeIf { it.isNotEmpty() } ?: depStationId.ifEmpty { "؟" },
                toName = arrStation?.name?.takeIf { it.isNotEmpty() } ?: arrStationId.ifEmpty { "؟" },
                fareEgp = priceMinor?.let { it / 100.0 },
                fareRoundTripEgp = null, // the search sells one-way; no round-trip price is published here
                seatsLeft = seats,
                seatsTotal = null, // neither operator publishes a bus total on the connection
                bookable = bookedOut != true && (seats?.let { it > 0 } ?: (bookedOut == false)),
                bookedOut = bookedOut,
                fareClassCode = fareCode,
                // The operator's own station record: coordinates/address
                // travel with the trip for the Maps handoff. Absent
                // record = nulls, and the screen searches by name.
                fromLatitude = depStation?.latitude,
                fromLongitude = depStation?.longitude,
                toLatitude = arrStation?.latitude,
                toLongitude = arrStation?.longitude,
                fromAddress = depStation?.address,
                toAddress = arrStation?.address,
            )
            if (trips.size >= BUS_MAX_TRIPS) break
        }
        return trips.sortedBy { it.departAt }
    }

    /** One city resolved live: GET /api/locations/{code}?type=city&locale=en answers {"code","name","country_code"}. */
    fun normalizeDistribusionCity(payload: Any?, wantCode: String): Pair<String, String>? {
        val root = asMap(payload) ?: return null
        val code = jsText(root["code"])
        val name = jsText(root["name"])
        if (code != wantCode || name.isEmpty()) return null
        return code to name
    }
}
