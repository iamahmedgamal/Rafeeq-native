package eg.rafeeq.app.transit

/**
 * Port of components/TransportPrices.jsx: the dated "starting price" panel legacy mounts at the bottom of the trains
 * and intercity tabs.
 *
 * The data is a snapshot of one travel day, not a live fare. The index carries meta.travelDate and meta.fetchedAt,
 * every row repeats both dates, and RoutePrice refuses to print a price without them, so the panel can never show a
 * number without also saying which day it covers and which day it was read. Nothing here upgrades a sample to a
 * fixed fare or hides an unconfirmed one.
 *
 * Pure: no Android types, so the fixture compares it with the legacy component case by case.
 */
object TransportPrices {
    /** Legacy PAGE: rows shown before «اعرض أكتر». */
    const val PAGE = 30

    const val INDEX_ASSET = "data/transportPrices.index.json.gz"
    fun chunkAsset(mode: String, file: String) = "data/transportPrices/$mode/$file.gz"

    data class Origin(val origin: String, val file: String, val rows: Int, val destinations: List<String>)

    data class Index(val travelDate: String, val fetchedAt: String, val trains: List<Origin>, val buses: List<Origin>) {
        fun origins(mode: String): List<Origin> = if (mode == "train") trains else buses
    }

    /** Legacy `kind==='train'?'train':'bus'`. */
    fun modeOf(kind: String): String = if (kind == "train") "train" else "bus"

    private fun originsOf(v: Any?): List<Origin> = (v as? List<*>)?.mapNotNull { raw ->
        val m = raw as? JMap ?: return@mapNotNull null
        val origin = T.strOr(m["origin"])
        val file = T.strOr(m["file"])
        if (origin.isEmpty() || file.isEmpty()) return@mapNotNull null
        Origin(
            origin, file,
            (m["rows"] as? Double)?.toInt() ?: 0,
            (m["destinations"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
        )
    } ?: emptyList()

    /** The snapshot index, or null when the asset is not the shape this panel reads. */
    fun index(root: Any?): Index? {
        val r = root as? JMap ?: return null
        val meta = r["meta"] as? JMap ?: return null
        val travelDate = T.strOr(meta["travelDate"])
        val fetchedAt = T.strOr(meta["fetchedAt"])
        if (travelDate.isEmpty() || fetchedAt.isEmpty()) return null
        return Index(
            travelDate, fetchedAt,
            originsOf((r["trains"] as? JMap)?.get("origins")),
            originsOf((r["buses"] as? JMap)?.get("origins"))
        )
    }

    /**
     * The legacy summary line. Legacy hard-codes the sample day in this string ("... ليوم 02/12/2026 (عينة)"); the
     * port reads the same day from the index instead, so a new snapshot can never sit under an old date line.
     */
    fun title(kind: String, travelDate: String): String =
        (if (kind == "train") "أسعار قطارات ليوم " else "أسعار أتوبيسات جو باص وسوبر جيت ليوم ") +
            DateFormat.dmy(travelDate) + " (عينة)"

    /** The amber line: the day the sample covers, the day it was read, and what it does not cover. */
    fun sampleNote(kind: String, travelDate: String, fetchedAt: String): String =
        "أقل سعر ظاهر لرحلات يوم " + DateFormat.dmy(travelDate) + " فقط، اتقرا يوم " + DateFormat.dmy(fetchedAt) +
            ". مش سعر ثابت، وأيام تانية ممكن تفرق. " + coverage(kind)

    fun coverage(kind: String): String = if (kind == "train")
        "التغطية جزئية: القاهرة والإسكندرية لكل المحطات الأونلاين، وباقي الخطوط مش كلها."
    else
        "مش كل خطوط جو باص وسوبر جيت ولا باقي الشركات. أسماء محطات سوبر جيت من الشركة إنجليزي فقط، والعربي المعروض هو اسم المدينة."

    val TRAIN_SOURCE = "حجز تذاكر السكة الحديد (ENR)" to "https://obs.enr.gov.eg/"
    val BUS_SOURCES = listOf("جو باص" to "https://go-bus.com/", "سوبر جيت" to "https://www.superjet.com.eg/")
    fun sources(kind: String): List<Pair<String, String>> = if (kind == "train") listOf(TRAIN_SOURCE) else BUS_SOURCES

    /** Legacy prints this right after the source links: the data is the operator's, not Rafeeq's. */
    const val SOURCES_TAIL = "(مواقع الشركات نفسها، مش رفيق)"

    const val INDEX_FAILED = "القائمة ما اتحمّلتش. جرّب تاني."
    const val ROWS_FAILED = "أسعار الخط ده ما اتحمّلتش. جرّب تاني."
    const val EMPTY = "مفيش رحلات مقروءة للخط ده يوم العينة. ده مش معناه إن مفيش رحلات."
    const val FROM = "من"
    const val TO = "إلى"
    fun more(n: Int) = "اعرض أكتر ($n)"

    /**
     * Legacy `shown`: the rows for the picked destination, trains ordered by departure time and buses by starting
     * price. Both comparators are total on the shipped snapshot (every row carries departAr, every bus row carries
     * startFrom), so the order is the same as the legacy sort.
     */
    fun shown(rows: List<JMap>?, to: String, mode: String): List<JMap> {
        if (rows == null || to.isEmpty()) return emptyList()
        val picked = rows.filter { row ->
            val d = T.strOr(row["destinationAr"]).ifEmpty { T.strOr(row["destination"]) }
            d.trim() == to
        }
        return if (mode == "train") picked.sortedBy { T.strOr(it["departAr"]) }
        else picked.sortedBy { (it["startFrom"] as? Double) ?: 0.0 }
    }

    /**
     * A stored service class is drawn only when it names a real class. The "unspecified" sentinel and a blank are not
     * classes, so neither is printed, and the separator is never left dangling when the class is the missing part.
     */
    private fun classText(raw: Any?): String =
        T.strOr(raw).trim().takeIf { it.isNotEmpty() && it != TransitCommunity.SERVICE_CLASS_NONE }.orEmpty()

    /** Row heading: the train number with its type and class, or the operator with its class for a bus. */
    fun headLine(mode: String, r: JMap): String = if (mode == "train") {
        "قطار " + T.strOr(r["trainNumber"]) +
            T.strOr(r["trainTypeAr"]).takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty() +
            classText(r["serviceClassAr"]).takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()
    } else listOf(T.strOr(r["operator"]).trim(), classText(r["serviceClass"]))
        .filter { it.isNotEmpty() }.joinToString(" · ")

    private fun place(name: String, station: String): String =
        name + station.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()

    /** Route line: Arabic city names, the operator's station names where they exist, then times and duration. */
    fun routeLine(mode: String, r: JMap): String {
        val from = place(T.strOr(r["originAr"]).ifEmpty { T.strOr(r["origin"]) }, T.strOr(r["originStationAr"]))
        val to = place(T.strOr(r["destinationAr"]).ifEmpty { T.strOr(r["destination"]) }, T.strOr(r["destinationStationAr"]))
        var line = "$from ← $to"
        if (mode == "train") {
            val dep = T.strOr(r["departAr"])
            val arr = T.strOr(r["arriveAr"])
            if (dep.isNotEmpty() && arr.isNotEmpty()) line += " · $dep ← $arr"
        }
        val dur = r["durationMinutes"] as? Double
        if (dur != null && dur != 0.0) line += " · " + T.str(dur) + " دقيقة"
        return line
    }

    /**
     * The English station line legacy adds under a bus row: the operator publishes English names only, so the row
     * shows both rather than letting the Arabic city name look like a station name.
     */
    fun stationEnLine(mode: String, r: JMap): String? {
        if (mode != "bus") return null
        val en = T.strOr(r["origin"])
        if (en.isEmpty()) return null
        if (T.strOr(r["originAr"]).isEmpty() && T.strOr(r["destinationAr"]).isEmpty()) return null
        return en + " ← " + T.strOr(r["destination"])
    }
}
