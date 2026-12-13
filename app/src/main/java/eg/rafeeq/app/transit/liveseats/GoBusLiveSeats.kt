package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import java.time.LocalDate

/**
 * GoBus live seats — public API, no account, no token.
 *
 * VERIFIED (Instinct live; regions shape re-verified with one call
 * 2026-12-11: 28 regions / 62 stations):
 * - GET https://go-bus.com/api/regionsWithStations ->
 *   [{TripRegion_Code, TripRegion_NameA, TripRegion_NameE, Stations:[
 *     {Code, NameA, NameE, TripRegion_Code, IsShowFromWeb_Cust_From,
 *      IsShowFromWeb_Cust_To, NameA_Short, ...}]}]
 *   Station Code is an Int16 (e.g. Tahrir = 8, Giza = 15).
 * - GET https://go-bus.com/api/getTrips?From=<code>&To=<code>
 *   &tripDate=d/M/yyyy -> trips carrying RemainChairs / TotalChairs.
 *   Date format is day/month/year ONLY; ISO throws. From/To are the
 *   station Codes above, never names.
 *
 * getTrips row fields beyond RemainChairs/TotalChairs were NOT
 * re-verified in this batch (one-call budget spent on regions), so
 * the parser reads departure/fare/class through defensive alias lists
 * and drops nothing it cannot name: a row with a real seat count but
 * no readable departure still surfaces count-only rather than being
 * hidden or given an invented hour. First live run must pin the
 * exact field names (manifest).
 *
 * Mapping: exact normalised name only (same rule as the bus board);
 * «القاهرة» the region never resolves to a station, and a station
 * name shared by two regions is ambiguous -> null, never a guess.
 * IsShowFromWeb_Cust_From/To false = not sold in that direction on
 * the web; such stations are excluded from that direction's picker.
 */
object GoBusLiveEndpoints {
    const val BASE = "https://go-bus.com/api"
    const val REGIONS = "$BASE/regionsWithStations"
    const val BOOKING_SITE = "https://go-bus.com"

    /** tripDate MUST be d/M/yyyy; ISO throws on their side. */
    fun tripsUrl(fromCode: String, toCode: String, date: LocalDate): String {
        val dmy = "${date.dayOfMonth}/${date.monthValue}/${date.year}"
        return "$BASE/getTrips?From=$fromCode&To=$toCode&tripDate=$dmy"
    }
}

data class GoBusRegion(val code: String, val nameAr: String, val stations: List<GoBusStation>)
data class GoBusStation(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val regionAr: String,
    val sellsFrom: Boolean,
    val sellsTo: Boolean,
)

object GoBusLiveNormalizers {

    fun parseRegions(payload: Any?): List<GoBusRegion> {
        val rows = lsList(payload) ?: return emptyList()
        val out = ArrayList<GoBusRegion>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val regionAr = lsText(row["TripRegion_NameA"])
            val stations = ArrayList<GoBusStation>()
            for (sRaw in lsList(row["Stations"]).orEmpty()) {
                val s = lsMap(sRaw) ?: continue
                val code = lsText(s["Code"])
                val nameAr = lsText(s["NameA"])
                if (code.isEmpty() || nameAr.isEmpty()) continue
                stations += GoBusStation(
                    code = code,
                    nameAr = nameAr,
                    nameEn = lsText(s["NameE"]),
                    regionAr = regionAr,
                    sellsFrom = s["IsShowFromWeb_Cust_From"] == true,
                    sellsTo = s["IsShowFromWeb_Cust_To"] == true,
                )
            }
            if (stations.isNotEmpty()) {
                out += GoBusRegion(lsText(row["TripRegion_Code"]), regionAr, stations)
            }
        }
        return out
    }

    /**
     * Exact-normalised station lookup for one direction. [regionAr]
     * disambiguates same-named stations; ambiguous without it -> null.
     */
    fun stationForPickerName(
        regions: List<GoBusRegion>,
        pickerName: String,
        regionAr: String? = null,
        departing: Boolean = true,
    ): GoBusStation? {
        val key = normaliseBusPlaceName(pickerName)
        if (key.isEmpty()) return null
        val regionKey = regionAr?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() }
        val matches = regions
            .filter { regionKey == null || normaliseBusPlaceName(it.nameAr) == regionKey }
            .flatMap { it.stations }
            .filter { if (departing) it.sellsFrom else it.sellsTo }
            .filter {
                normaliseBusPlaceName(it.nameAr) == key ||
                    (it.nameEn.isNotEmpty() && normaliseBusPlaceName(it.nameEn) == key)
            }
        return matches.singleOrNull()
    }

    private val DEPART_KEYS = listOf(
        "DepartureTime", "DepartTime", "TripTime", "Time", "DateTime", "DepartureDateTime",
    )
    private val ARRIVE_KEYS = listOf("ArrivalTime", "ArriveTime", "ArrivalDateTime")
    private val FARE_KEYS = listOf("Price", "Fare", "TicketPrice", "SeatPrice")
    private val CLASS_KEYS = listOf("ClassName", "BusClass", "CategoryName", "TripClass")

    private fun firstText(row: Map<*, *>, keys: List<String>): String {
        for (k in keys) {
            val v = lsText(row[k])
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun firstFare(row: Map<*, *>, keys: List<String>): Double? {
        for (k in keys) lsFare(row[k])?.let { return it }
        return null
    }

    /**
     * getTrips payload -> trips with RemainChairs as the count.
     * Accepts a bare list or an object wrapping one (data/Trips/result)
     * until the exact envelope is pinned live. RemainChairs missing =
     * uncertain (null), 0 = sold out. TotalChairs only when positive.
     */
    fun parseTrips(payload: Any?, fromName: String, toName: String): List<LiveTrip> {
        val rows = lsList(payload)
            ?: lsMap(payload)?.let { root ->
                lsList(root["data"]) ?: lsList(root["Trips"]) ?: lsList(root["result"])
            }
            ?: return emptyList()
        val trips = ArrayList<LiveTrip>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val seats = lsSeats(row["RemainChairs"])
            val total = lsSeats(row["TotalChairs"])?.takeIf { it > 0 }
            if (seats == null && total == null && firstText(row, DEPART_KEYS).isEmpty()) continue
            val departRaw = firstText(row, DEPART_KEYS)
            trips += LiveTrip(
                id = "gobus:${lsText(row["TripData_Id"])}:${lsText(row["TripSubData_Id"])}:$departRaw",
                operator = BusOperatorIds.GOBUS,
                departAt = departRaw.ifEmpty { null },
                arriveAt = firstText(row, ARRIVE_KEYS).ifEmpty { null },
                className = firstText(row, CLASS_KEYS).ifEmpty { null },
                fromName = fromName,
                toName = toName,
                fareEgp = firstFare(row, FARE_KEYS),
                seatsLeft = seats,
                seatsTotal = total,
                bookingUrl = GoBusLiveEndpoints.BOOKING_SITE,
            )
            if (trips.size >= 80) break
        }
        return trips.sortedBy { it.departAt ?: "9999" }
    }
}

/** Wiring injects HTTP: GET url -> parsed JSON (MiniJson), null/throw on failure, Blocked on 403/429. */
class GoBusLiveSeatsSource(
    private val getJson: suspend (String) -> Any?,
    private val fromName: () -> String = { "" },
    private val toName: () -> String = { "" },
) : LiveSeatsSource {
    override val operator = BusOperatorIds.GOBUS
    override val bookingUrl = GoBusLiveEndpoints.BOOKING_SITE

    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        if (fromId.isEmpty() || toId.isEmpty()) return null
        val payload = getJson(GoBusLiveEndpoints.tripsUrl(fromId, toId, date)) ?: return null
        return GoBusLiveNormalizers.parseTrips(payload, fromName(), toName())
    }
}
