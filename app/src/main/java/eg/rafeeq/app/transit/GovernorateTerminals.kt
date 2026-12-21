package eg.rafeeq.app.transit

import android.content.Context

/**
 * Governorate transport terminals («مواقف») — the rows a published terminal layer carries, in the shape the stands
 * card already renders, so the existing card, city chips and search work without a second screen.
 *
 * Where the rows come from (scripts/gen-terminals.py rebuilds the asset from the published files): the Transport
 * for Cairo terminal polygons for Greater Cairo and Alexandria (CC BY 4.0), joined to the same city's GTFS for the
 * lines whose trips end at that terminal. The coordinate is the centroid of the published polygon, never a guessed
 * point; a terminal the join could not place carries no line count, which is not the same as zero lines.
 *
 * Every row keeps its provenance: `source` (the layer's own page), `sourceDocumentDate` (the layer's file date),
 * `readAt` (the day it was read), `join` (how the line count was attached) and `stops` (how many feed stops that
 * count merged). `tariff` is the governorate's decision — its state and page, and an amount only where the page
 * prints numbers (it does not, for these two regions), so no fare is ever invented here.
 */
object GovernorateTerminals {

    const val ASSET = "data/terminals.json"

    /** The join methods the generator may write; anything else is not a row this build knows how to read. */
    val JOINS = setOf("", "name", "geo150", "name_union", "geo_union")

    /**
     * Why a governorate has no published stands, when the data says so.
     *
     * `meta.absentGovernorates` carries the reason beside the data itself: an empty governorate is a fact about
     * what has been published, not about transport in that place. The card prints this instead of letting a zero
     * read as «there are no buses there» (main, 19 Dec).
     */
    fun absenceReason(root: JMap?, governorate: String): String? {
        if (root == null || governorate.isBlank()) return null
        val meta = T.jmap(root["meta"])
        val absent = T.jmap(meta["absentGovernorates"])
        val entry = absent[governorate] ?: return null
        val reason = when (entry) {
            is String -> entry
            is Map<*, *> -> T.strOr(entry["reason"])
            else -> ""
        }.trim()
        val readAt = (entry as? Map<*, *>)?.let { T.strOr(it["readAt"]).trim() } ?: ""
        if (reason.isEmpty()) return null
        return if (readAt.isEmpty()) reason else eg.rafeeq.app.i18n.TransitServicesChrome.tr(
            "{reason} آخر قراءة {date}.",
            mapOf("reason" to reason, "date" to eg.rafeeq.app.transit.DateFormat.ar(readAt)),
        )
    }

    /**
     * Rows in the stands card's own shape (hub / city / lat / lng / routes), plus the provenance fields the card
     * prints or ignores. Pure: the asset's parsed JSON in, rows out, so the rules are unit-tested on the JVM.
     */
    fun rows(root: JMap?): List<JMap> {
        if (root == null) return emptyList()
        val lineNames = T.jmap(root["lines"])
        val terminals = root["terminals"] as? List<*> ?: return emptyList()
        return terminals.mapNotNull { raw ->
            val row = raw as? JMap ?: return@mapNotNull null
            val id = T.strOr(row["id"]).trim()
            val hub = T.strOr(row["hub"]).trim().ifEmpty { T.strOr(row["nameEn"]).trim() }
            val lat = row["lat"] as? Double
            val lng = row["lng"] as? Double
            val join = T.strOr(row["join"]).trim()
            if (id.isEmpty() || hub.isEmpty() || lat == null || lng == null || join !in JOINS) return@mapNotNull null
            if (!T.hasCatalogCoordinates(lat, lng)) return@mapNotNull null
            val lineIds = (row["lineIds"] as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            val routes = lineIds.map { lineNames[it]?.let { name -> T.strOr(name) } ?: it }.filter { it.isNotEmpty() }
            val stops = (row["stops"] as? Double)?.toInt() ?: 0
            val out = LinkedHashMap(row)
            out["hub"] = hub
            out["city"] = T.strOr(row["city"]).trim()
            out["lat"] = lat
            out["lng"] = lng
            out["routes"] = routes
            out["uiKey"] = id
            out["note"] = note(join, stops)
            out
        }
    }

    /**
     * What the row has to say about its own line count. A count merged from several feed stops says so, because a
     * merged number is not one terminal's number; an unjoined row says nothing here (the card already prints that
     * the lines are not recorded).
     */
    fun note(join: String, stops: Int): String = when (join) {
        "name_union", "geo_union" ->
            "عدد الخطوط مجموع من $stops وقفات متطابقة المكان في بيانات المشغّل."
        else -> ""
    }

    /**
     * The second published layer: OpenStreetMap bus stations (ODbL) outside the Transport for Cairo regions, added
     * 20 Dec because a person in Assiut or Luxor opened المواقف and found nothing — the TfC layer only covers Greater
     * Cairo and Alexandria. These rows carry a published point and a reverse-geocoded governorate; their line count
     * is unknown (`linesKnown = false`), which is not zero lines.
     */
    const val ASSET_OSM = "data/terminals-osm.json"

    /**
     * Both published layers, TfC first: its rows carry the line counts, the OSM rows add the governorates it never
     * covered. One failing asset does not take the other down with it.
     */
    fun load(context: Context): List<JMap> =
        readRows(context, ASSET) + readRows(context, ASSET_OSM)

    private fun readRows(context: Context, asset: String): List<JMap> = runCatching {
        val text = context.applicationContext.assets.open(asset)
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        rows(MiniJson.parse(text) as? JMap)
    }.getOrDefault(emptyList())
}
