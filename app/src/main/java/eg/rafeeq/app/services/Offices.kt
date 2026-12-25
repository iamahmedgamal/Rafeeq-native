package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONObject

/**
 * The offices behind «أقرب مكتب» (19 Dec): 1,145 offices, 747 of them with an official coordinate.
 *
 * The rule the data was built on is the rule the screen follows: no office without an official source, and no
 * invented coordinate. Traffic and insurance offices carry real coordinates, so their button computes the nearest
 * one; passports and tax offices carry a written address and nothing else, so they get the list and a maps search by
 * name instead of a button that cannot answer. Civil registry, notary and civil-status offices are a documented gap
 * and get no section at all.
 */
object Offices {
    data class Office(
        val id: String,
        val type: String,
        val typeAr: String,
        val officeType: String,
        val name: String,
        val governorate: String,
        val city: String,
        val address: String,
        val lat: Double?,
        val lon: Double?,
        val sourceUrl: String,
        val coordinateStatus: String = "",
    ) {
        /** A pair alone is not a verified office pin. Use the dataset's explicit official coordinate marker. */
        val hasCoordinate: Boolean get() = coordinateStatus == "official" && sourceUrl.startsWith("https://") &&
            lat != null && lon != null && lat.isFinite() && lon.isFinite() &&
            lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)
        fun directionsUrl(): String? = if (hasCoordinate) "https://www.google.com/maps/dir/?api=1&destination=$lat,$lon" else null
    }

    /** The service types that have offices at all, and whether their offices carry a coordinate. */
    enum class Kind(val key: String, val labelAr: String, val located: Boolean) {
        TRAFFIC("traffic", "المرور", true),
        INSURANCE("insurance", "التأمينات", true),
        PASSPORT("passport", "الجوازات", false),
        TAX("tax", "الضرائب", false),
        // Documented gaps, named so the service page can say so out loud instead of hiding the block (Ahmed,
        // 19 Dec): the app holds no civil-registry and no notary office list.
        CIVIL("civil", "الأحوال المدنية", false),
        NOTARY("notary", "الشهر العقاري", false),
    }

        // One field, not two (main, 25 Dec): the key and the value it belongs to were separate volatiles written
        // one after the other, so a reader on another thread could pair the new value with the old key.
    @Volatile private var cache: Pair<String, List<Office>>? = null

    fun all(context: Context): List<Office> {
        // Keyed by the installed pack identity (main, 24 Dec): a published offices guide never reached a running
        // process, because the cache had no version in its key.
        val key = eg.rafeeq.app.datapacks.DataPacks.installedVersion(context, "officesData").toString() +
            ":" + eg.rafeeq.app.datapacks.DataPacks.installedHash(context, "officesData")
        cache?.let { (k, list) -> if (k == key) return list }
        return synchronized(this) {
            val hit = cache
            if (hit != null && hit.first == key) hit.second else runCatching {
                // A dashboard publish first, the asset in the APK as the floor — the same order the services and
                // transit loaders read in.
                val text = eg.rafeeq.app.datapacks.DataPacks.readInstalledText(context, "officesData")
                    ?: context.assets.open("data/offices-data.json").bufferedReader().use { it.readText() }
                val rows = JSONObject(text).optJSONArray("offices") ?: return@runCatching emptyList()
                buildList {
                    for (i in 0 until rows.length()) {
                        val o = rows.optJSONObject(i) ?: continue
                        val id = o.optString("id").trim()
                        if (id.isEmpty()) continue
                        add(
                            Office(
                                id = id,
                                type = o.optString("service_type").trim(),
                                typeAr = o.optString("service_type_ar").trim(),
                                officeType = o.optString("office_type").trim(),
                                name = o.optString("name").trim(),
                                governorate = o.optString("governorate").trim(),
                                city = o.optString("city").trim(),
                                address = o.optString("address").trim(),
                                lat = o.optDouble("lat").takeIf { !it.isNaN() },
                                lon = o.optDouble("lon").takeIf { !it.isNaN() },
                                sourceUrl = o.optString("source_url").trim(),
                                coordinateStatus = o.optString("coord_status").trim(),
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList()).also { cache = key to it }
        }
    }

    fun of(context: Context, kind: Kind): List<Office> = all(context).filter { it.type == kind.key }

    /**
     * Services whose answer is a published figure, not a place to go. A numbers service that showed «أقرب مكتب»
     * and a 572-office list was answering a question nobody asked (review, 19 Dec: the social-insurance wage limits
     * are read, not visited). Named one by one so the rule stays a claim about these services.
     */
    private val readOnlyServices = setOf("social-insurance-limits")

    /**
     * Which office kind a service points at, or null when the app holds no office list for it. The service catalogue
     * names its own kind, and the four here are the four the data covers — everything else (civil registry, notary,
     * civil status) is a documented gap and shows no section.
     */
    fun kindFor(serviceId: String, name: String): Kind? {
        val hay = (serviceId + " " + name).lowercase()
        if (serviceId in readOnlyServices) return null
        // A court service filed by a lawyer is not a civil-registry visit, even though «إقامة دعوى» carries the same
        // letters as «الإقامة» (review, 19 Dec): the lawyer rows get no office block at all.
        if (hay.contains("محام") || hay.contains("lawyer") || hay.contains("دعوى")) return null
        return when {
            hay.contains("passport") || hay.contains("جواز") -> Kind.PASSPORT
            hay.contains("traffic") || hay.contains("driving") || hay.contains("مرور") || hay.contains("رخصة") -> Kind.TRAFFIC
            // «التأمين الصحي الشامل» is a health service, not a social-insurance office: matching on «تأمين» alone sent
            // it to the social-insurance list (review, 19 Dec).
            hay.contains("insurance") && !hay.contains("health") -> Kind.INSURANCE
            hay.contains("تأمين") && !hay.contains("صحي") -> Kind.INSURANCE
            hay.contains("tax") || hay.contains("ضريب") -> Kind.TAX
            // A health certificate issued about a marriage is a health service, not a civil-registry office.
            hay.contains("صحي") -> null
            hay.contains("civil") || hay.contains("احوال") || hay.contains("سجل مدني") || hay.contains("قومي") ||
                hay.contains("ميلاد") || hay.contains("زواج") || hay.contains("طلاق") || hay.contains("وفاة") ||
                hay.contains("عائلي") || hay.contains("محل الاقامة") -> Kind.CIVIL
            hay.contains("notary") || hay.contains("توثيق") || hay.contains("شهر عقاري") || hay.contains("توكيل") ||
                hay.contains("عقار") || hay.contains("تصرفات") -> Kind.NOTARY
            else -> null
        }
    }

    /** The nearest office that actually has a coordinate, with its distance in kilometres. */
    fun nearest(offices: List<Office>, lat: Double, lon: Double): Pair<Office, Double>? {
        if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return offices.asSequence()
            .filter { it.hasCoordinate }
            .map { it to distanceKm(lat, lon, it.lat!!, it.lon!!) }
            .minByOrNull { it.second }
    }

    /** Great-circle distance in kilometres; only used to order real coordinates, never to invent one. */
    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLon / 2) * Math.sin(dLon / 2)
        return 2 * r * Math.asin(Math.sqrt(a.coerceIn(0.0, 1.0)))
    }
}
