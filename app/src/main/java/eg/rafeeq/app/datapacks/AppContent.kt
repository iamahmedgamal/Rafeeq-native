package eg.rafeeq.app.datapacks

import eg.rafeeq.app.transit.MiniJson
import java.net.URI
import java.time.LocalDate
import java.time.ZoneId

/** The dashboard publishes a complete list of partial overrides, not replacement catalogues.
 * All 38 CONTENT_KINDS from web `src/utils/appContent.js` are registered and validated strictly
 * before installation; invalid rows are rejected individually so one bad row never drops the rest. */
data class ContentSource(val url: String, val date: String)
data class ContentOverride(
    val kind: String,
    val id: String,
    val rowId: String?,
    val patch: Map<String, Any?>,
    val source: ContentSource,
    val keys: Map<String, String> = emptyMap(),
) {
    fun text(key: String): String? = patch[key] as? String
    fun number(key: String): Double? = (patch[key] as? Number)?.toDouble()
    fun strings(key: String): List<String>? = (patch[key] as? List<*>)?.map { it as String }
    fun keyValue(name: String): String? = keys[name]
}

private enum class FieldType {
    STRING, STRING_LIST, FEES, VISA_COSTS, COORDINATE,
    ANGLE, MINUTES, OFFSET, PRICE, CLOCK, HOLIDAY_STATUS,
}

private data class KindSpec(
    val fields: Map<String, FieldType>,
    val keyFields: List<String>,
    val ownCopy: Boolean = false,
)

class AppContent private constructor(private val rows: List<ContentOverride>, val rejected: Int = 0) {
    fun row(kind: String, id: String, rowId: String? = null): ContentOverride? =
        rows.lastOrNull { it.kind == kind && it.id == id && it.rowId == rowId }

    fun rowByKeys(kind: String, keys: Map<String, String>): ContentOverride? =
        // An empty map is not a match (review, 8.6): keys.all {} is true on an empty map, so a caller that built
        // its map conditionally patched the last row of that kind - the wrong entity, silently.
        if (keys.isEmpty()) null
        else rows.lastOrNull { it.kind == kind && keys.all { (k, v) -> it.keys[k] == v } }

    fun rows(kind: String): List<ContentOverride> = rows.filter { it.kind == kind }

    fun refused(): Boolean = rows.isEmpty() && rejected > 0

    companion object {
        val EMPTY = AppContent(emptyList())

        private val specs: Map<String, KindSpec> = mapOf(
            "placeServices" to KindSpec(mapOf("serviceIds" to FieldType.STRING_LIST), listOf("itemId")),
            "placeCreate" to KindSpec(
                mapOf(
                    "serviceId" to FieldType.STRING, "name" to FieldType.STRING,
                    "address" to FieldType.STRING, "hours" to FieldType.STRING,
                    "phone" to FieldType.STRING, "url" to FieldType.STRING,
                    "lat" to FieldType.COORDINATE, "lng" to FieldType.COORDINATE,
                ),
                listOf("itemId"),
            ),
            "placeDetails" to KindSpec(
                mapOf(
                    "name" to FieldType.STRING, "lat" to FieldType.COORDINATE,
                    "lng" to FieldType.COORDINATE, "address" to FieldType.STRING,
                    "hours" to FieldType.STRING, "phone" to FieldType.STRING,
                    "url" to FieldType.STRING,
                ),
                listOf("itemId"),
            ),
            "schoolDocumentCreate" to KindSpec(
                mapOf("text" to FieldType.STRING, "classification" to FieldType.STRING, "serviceId" to FieldType.STRING),
                listOf("itemId", "rowId"),
            ),
            "schoolDocument" to KindSpec(
                mapOf("text" to FieldType.STRING, "classification" to FieldType.STRING, "serviceId" to FieldType.STRING),
                listOf("itemId", "rowId"),
            ),
            "schoolFlow" to KindSpec(mapOf("age" to FieldType.STRING, "steps" to FieldType.STRING_LIST), listOf("itemId")),
            "schoolGuide" to KindSpec(mapOf("title" to FieldType.STRING, "points" to FieldType.STRING_LIST), listOf("itemId")),
            "variantLogistics" to KindSpec(
                mapOf("online" to FieldType.STRING, "duration" to FieldType.STRING, "fees" to FieldType.FEES),
                listOf("serviceId", "variantId"),
            ),
            "visaCreate" to KindSpec(
                mapOf(
                    "country" to FieldType.STRING, "countryEn" to FieldType.STRING,
                    "intro" to FieldType.STRING, "name" to FieldType.STRING,
                    "eligibility" to FieldType.STRING, "docs" to FieldType.STRING_LIST,
                    "steps" to FieldType.STRING_LIST, "where" to FieldType.STRING_LIST,
                    "caveats" to FieldType.STRING_LIST,
                ),
                listOf("countryId", "typeId"),
            ),
            "variantCreate" to KindSpec(
                mapOf("name" to FieldType.STRING, "docs" to FieldType.STRING_LIST, "steps" to FieldType.STRING_LIST, "note" to FieldType.STRING),
                listOf("serviceId", "variantId"),
            ),
            "variants" to KindSpec(
                mapOf("name" to FieldType.STRING, "docs" to FieldType.STRING_LIST, "steps" to FieldType.STRING_LIST, "note" to FieldType.STRING),
                listOf("serviceId", "variantId"),
            ),
            "embassyDetails" to KindSpec(
                mapOf("address" to FieldType.STRING, "phone" to FieldType.STRING, "hours" to FieldType.STRING, "url" to FieldType.STRING),
                listOf("cityId"),
            ),
            "embassyNote" to KindSpec(mapOf("note" to FieldType.STRING), listOf("cityId")),
            "consularGuide" to KindSpec(
                mapOf("docs" to FieldType.STRING, "steps" to FieldType.STRING_LIST, "note" to FieldType.STRING),
                listOf("itemId"),
            ),
            "travelOverview" to KindSpec(
                mapOf("intro" to FieldType.STRING, "visaCentersNote" to FieldType.STRING),
                listOf("countryId"),
            ),
            "travelCenter" to KindSpec(
                mapOf("name" to FieldType.STRING, "city" to FieldType.STRING, "address" to FieldType.STRING, "addressNote" to FieldType.STRING),
                listOf("countryId", "centerId"),
            ),
            "visaContact" to KindSpec(
                mapOf(
                    "address" to FieldType.STRING, "phone" to FieldType.STRING,
                    "email" to FieldType.STRING, "days" to FieldType.STRING,
                    "appointmentHours" to FieldType.STRING_LIST, "note" to FieldType.STRING,
                ),
                listOf("countryId", "typeId"),
            ),
            "visaPractical" to KindSpec(
                mapOf("costs" to FieldType.VISA_COSTS, "medical" to FieldType.STRING),
                listOf("countryId", "typeId"),
            ),
            "visaEligibility" to KindSpec(
                mapOf("eligibility" to FieldType.STRING, "caveats" to FieldType.STRING_LIST),
                listOf("countryId", "typeId"),
            ),
            "visaDocument" to KindSpec(
                mapOf(
                    "text" to FieldType.STRING, "classification" to FieldType.STRING,
                    "issuerText" to FieldType.STRING, "issuerUrl" to FieldType.STRING,
                    "issuerDirectoryUrl" to FieldType.STRING,
                ),
                listOf("countryId", "typeId", "rowId"),
            ),
            "visaProcedure" to KindSpec(
                mapOf("steps" to FieldType.STRING_LIST, "where" to FieldType.STRING_LIST),
                listOf("countryId", "typeId"),
            ),
            "visaNote" to KindSpec(mapOf("note" to FieldType.STRING), listOf("countryId", "typeId")),
            "emergencyNumbers" to KindSpec(mapOf("name" to FieldType.STRING, "note" to FieldType.STRING), listOf("itemId")),
            "schoolPortal" to KindSpec(mapOf("name" to FieldType.STRING, "url" to FieldType.STRING), listOf("itemId")),
            "abroadService" to KindSpec(mapOf("name" to FieldType.STRING, "url" to FieldType.STRING), listOf("itemId")),
            "metroSubscription" to KindSpec(mapOf("price" to FieldType.STRING, "note" to FieldType.STRING), listOf("itemId")),
            "metroLine" to KindSpec(mapOf("name" to FieldType.STRING, "note" to FieldType.STRING), listOf("itemId")),
            "metroStation" to KindSpec(
                mapOf("note" to FieldType.STRING, "lat" to FieldType.COORDINATE, "lng" to FieldType.COORDINATE),
                listOf("itemId"),
            ),
            "independenceText" to KindSpec(
                mapOf(
                    "textAr" to FieldType.STRING, "textEn" to FieldType.STRING,
                    "shortAr" to FieldType.STRING, "shortEn" to FieldType.STRING,
                    "checkAr" to FieldType.STRING, "checkEn" to FieldType.STRING,
                ),
                listOf("itemId"),
                ownCopy = true,
            ),
            "officialSource" to KindSpec(
                mapOf("name" to FieldType.STRING, "nameEn" to FieldType.STRING, "domain" to FieldType.STRING),
                listOf("itemId"),
            ),
            "socialLink" to KindSpec(mapOf("name" to FieldType.STRING, "url" to FieldType.STRING), listOf("itemId"), ownCopy = true),
            "nileBusRoute" to KindSpec(
                mapOf("departs" to FieldType.STRING, "returns" to FieldType.STRING, "duration" to FieldType.STRING),
                listOf("itemId"),
            ),
            "nileBusNotice" to KindSpec(mapOf("note" to FieldType.STRING, "caveats" to FieldType.STRING), listOf("itemId")),
            "vaccineEvidenceNote" to KindSpec(mapOf("summary" to FieldType.STRING, "limit" to FieldType.STRING), listOf("itemId")),
            "holidayRow" to KindSpec(
                mapOf("name" to FieldType.STRING, "note" to FieldType.STRING, "closes" to FieldType.HOLIDAY_STATUS),
                listOf("itemId"),
            ),
            "uiText" to KindSpec(mapOf("text" to FieldType.STRING), listOf("itemId"), ownCopy = true),
            "prayerMethod" to KindSpec(
                mapOf(
                    "fajrAngle" to FieldType.ANGLE, "ishaAngle" to FieldType.ANGLE,
                    "ishaMinutes" to FieldType.MINUTES, "maghribAngle" to FieldType.ANGLE,
                    "maghribMinutes" to FieldType.MINUTES, "offsetFajr" to FieldType.OFFSET,
                    "offsetSunrise" to FieldType.OFFSET, "offsetDhuhr" to FieldType.OFFSET,
                    "offsetAsr" to FieldType.OFFSET, "offsetMaghrib" to FieldType.OFFSET,
                    "offsetIsha" to FieldType.OFFSET, "name" to FieldType.STRING,
                ),
                listOf("itemId"),
            ),
            "transportPriceRow" to KindSpec(
                mapOf("price" to FieldType.PRICE, "departure" to FieldType.CLOCK, "note" to FieldType.STRING),
                listOf("itemId"),
            ),
        )

        val SUPPORTED_KINDS: Set<String> = specs.keys

        private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")
        private val customDocPattern = Regex("custom-[a-z0-9][a-z0-9-]{0,39}")
        private val customPlacePattern = Regex("custom-office-[a-z0-9][a-z0-9-]{0,31}")
        private val customVisaPattern = Regex("custom-[a-z0-9][a-z0-9-]{0,39}")
        private val badText = Regex("<[^>]*>|javascript:|data:text|[٠-٩۰-۹]", RegexOption.IGNORE_CASE)
        private val feeStates = setOf("current", "unconfirmed", "undated", "conflict", "reported", "not_published")
        private val visaCostKinds = setOf("base", "appointment", "extra", "total", "other")
        private val visaCostStates = setOf("source-stated", "unconfirmed", "estimate", "varies")
        private val holidayStatuses = setOf("banks", "gov", "both", "partial", "open", "closed")
        private val pricePattern = Regex("(?:0|[1-9]\\d{0,6})(?:\\.\\d{1,2})?")
        private val clockPattern = Regex("([01]\\d|2[0-3]):[0-5]\\d")
        private val metroPrice = Regex("\\d{1,5}(?:\\.\\d{1,2})?(?: ?[–-] ?\\d{1,5}(?:\\.\\d{1,2})?)? ج")
        private val metroSourceKinds = setOf("metroSubscription", "metroLine", "metroStation")
        private val coordKinds = setOf("placeDetails", "placeCreate", "metroStation")

        private fun clean(value: Any?): String? = (value as? String)?.trim()?.takeIf {
            it.isNotEmpty() && it.length <= 600 && !badText.containsMatchIn(it)
        }
        private fun obj(value: Any?): Map<String, Any?>? {
            val map = value as? Map<*, *> ?: return null
            if (map.keys.any { it !is String }) return null
            @Suppress("UNCHECKED_CAST")
            return map as Map<String, Any?>
        }
        private fun official(host: String) = host == "gov.eg" || host.endsWith(".gov.eg")
        private fun mobilityCairo(host: String) = host == "mobilitycairo.com" || host.endsWith(".mobilitycairo.com")
        private fun edaEgypt(host: String) = host == "edaegypt.gov.eg" || host.endsWith(".edaegypt.gov.eg")
        private fun validHttps(url: String?): URI? {
            val raw = url?.trim().orEmpty()
            val uri = runCatching { URI(raw) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", true) || uri.userInfo != null || uri.host.isNullOrBlank()) return null
            return uri
        }
        private fun numIn(value: Any?, min: Double, max: Double): Double? {
            val d = (value as? Number)?.toDouble() ?: return null
            return if (d.isFinite() && d in min..max) d else null
        }

        fun parse(text: String?, today: LocalDate = LocalDate.now(ZoneId.of("Africa/Cairo"))): AppContent? {
            val root = obj(MiniJson.parse(text ?: return null)) ?: return null
            val doc = if (root.containsKey("document")) obj(root["document"]) ?: return null else root
            if ((doc["schemaVersion"] as? Number)?.toDouble() != 1.0) return null
            val input = doc["items"] as? List<*> ?: return null
            if (input.size > 500) return null
            val rows = ArrayList<ContentOverride>(input.size)
            var rejected = 0
            for (raw in input) {
                val row = override(raw, today)
                if (row == null) rejected++ else rows += row
            }
            return AppContent(rows, rejected)
        }

        /** One row, or null when this row does not match the contract. Never affects the other rows. */
        private fun override(raw: Any?, today: LocalDate): ContentOverride? {
            val item = obj(raw) ?: return null
            val kind = item["kind"] as? String ?: return null
            val spec = specs[kind] ?: return null

            val keys = linkedMapOf<String, String>()
            for (kf in spec.keyFields) {
                val kv = (item[kf] as? String)?.takeIf(idPattern::matches) ?: return null
                keys[kf] = kv
            }
            val primaryId = keys[spec.keyFields.first()] ?: return null
            val secondaryId = if (spec.keyFields.size >= 2) keys[spec.keyFields[1]] else null

            val url: String
            val host: String
            val date: String
            if (spec.ownCopy) {
                url = (item["sourceUrl"] as? String)?.takeIf { validHttps(it) != null } ?: ""
                host = if (url.isNotEmpty()) validHttps(url)?.host?.lowercase().orEmpty() else ""
                date = (item["sourceDate"] as? String).orEmpty()
                if (date.isNotEmpty()) {
                    val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
                    if (parsedDate.toString() != date || parsedDate > today.plusDays(1)) return null
                }
            } else {
                val rawUrl = item["sourceUrl"] as? String ?: return null
                val uri = validHttps(rawUrl) ?: return null
                url = rawUrl
                host = uri.host.lowercase()
                date = item["sourceDate"] as? String ?: return null
                val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
                if (parsedDate.toString() != date || parsedDate > today.plusDays(1)) return null
            }

            val patch = obj(item["patch"]) ?: return null
            if (patch.isEmpty() || !spec.fields.keys.containsAll(patch.keys)) return null
            val normalized = linkedMapOf<String, Any?>()
            for ((key, value) in patch) {
                val type = spec.fields[key] ?: return null
                normalized[key] = when (type) {
                    FieldType.STRING -> clean(value) ?: return null
                    FieldType.STRING_LIST -> {
                        val list = value as? List<*> ?: return null
                        if (list.isEmpty() || list.size > 20) return null
                        list.map { clean(it) ?: return null }
                    }
                    FieldType.FEES -> {
                        val list = value as? List<*> ?: return null
                        if (list.isEmpty() || list.size > 12) return null
                        list.map { rawFee ->
                            val fee = obj(rawFee) ?: return null
                            if (fee.keys != setOf("label", "price", "state")) return null
                            val label = clean(fee["label"]) ?: return null
                            val price = clean(fee["price"]) ?: return null
                            val state = fee["state"] as? String ?: return null
                            if (state !in feeStates) return null
                            if (state == "current" && (!official(host) || (price != "بدون رسوم" && !pricePattern.matches(price)))) return null
                            mapOf("label" to label, "price" to price, "state" to state)
                        }
                    }
                    FieldType.VISA_COSTS -> {
                        val list = value as? List<*> ?: return null
                        if (list.isEmpty() || list.size > 12) return null
                        list.map { rawCost ->
                            val cost = obj(rawCost) ?: return null
                            if (!setOf("label", "amount", "kind", "state", "note").containsAll(cost.keys)) return null
                            val label = clean(cost["label"]) ?: return null
                            val amount = clean(cost["amount"]) ?: return null
                            val cKind = cost["kind"] as? String ?: return null
                            val cState = cost["state"] as? String ?: return null
                            if (cKind !in visaCostKinds || cState !in visaCostStates) return null
                            val note = cost["note"]?.let { clean(it) ?: return null }
                            buildMap<String, String> {
                                put("label", label); put("amount", amount); put("kind", cKind); put("state", cState)
                                if (note != null) put("note", note)
                            }
                        }
                    }
                    FieldType.COORDINATE -> numIn(value, -180.0, 180.0) ?: return null
                    FieldType.ANGLE -> numIn(value, 5.0, 25.0) ?: return null
                    FieldType.MINUTES -> numIn(value, 0.0, 180.0) ?: return null
                    // An offset is a correction of minutes, not a redefinition of the prayer (review, 8.5):
                    // ±120 let a typo like 60 instead of 6 ship to every user, who then prays an hour late.
                    FieldType.OFFSET -> numIn(value, -30.0, 30.0) ?: return null
                    FieldType.PRICE -> numIn(value, 0.0, 100000.0) ?: return null
                    FieldType.CLOCK -> (value as? String)?.trim()?.takeIf(clockPattern::matches) ?: return null
                    FieldType.HOLIDAY_STATUS -> (value as? String)?.trim()?.takeIf { it in holidayStatuses } ?: return null
                }
            }

            // Cross-field and domain checks mirroring web appContent.js.
            if (kind in coordKinds) {
                val hasLat = normalized.containsKey("lat")
                val hasLng = normalized.containsKey("lng")
                if (hasLat != hasLng) return null
                if (hasLat) {
                    val lat = normalized["lat"] as Double
                    val lng = normalized["lng"] as Double
                    if (lat !in -90.0..90.0 || (lat == 0.0 && lng == 0.0)) return null
                }
            }
            if (kind == "schoolDocument" || kind == "schoolDocumentCreate") {
                if (normalized["text"] == null || normalized["classification"] !in setOf("document", "guidance")) return null
                if (normalized["classification"] == "guidance" && normalized.containsKey("serviceId")) return null
                if (normalized["serviceId"]?.let { !idPattern.matches(it as String) } == true) return null
                if (kind == "schoolDocumentCreate" && !customDocPattern.matches(keys["rowId"] ?: "")) return null
            }
            if (kind == "visaDocument") {
                if (normalized["text"] == null || normalized["classification"] !in setOf("document", "guidance")) return null
                for (uKey in listOf("issuerUrl", "issuerDirectoryUrl")) {
                    if (normalized.containsKey(uKey) && validHttps(normalized[uKey] as? String) == null) return null
                }
            }
            if (kind == "placeCreate") {
                if (!customPlacePattern.matches(primaryId)) return null
                if (!setOf("serviceId", "name", "address", "hours").all(normalized::containsKey)) return null
            }
            if (kind == "placeServices") {
                val ids = (normalized["serviceIds"] as? List<*>) ?: return null
                if (ids.toSet().size != ids.size) return null
            }
            if (kind == "variantCreate") {
                if (!setOf("name", "docs", "steps", "note").all(normalized::containsKey)) return null
            }
            if (kind == "visaCreate") {
                if (!customVisaPattern.matches(keys["countryId"] ?: "") && !customVisaPattern.matches(keys["typeId"] ?: "")) return null
                if (!spec.fields.keys.all(normalized::containsKey)) return null
            }
            if (kind == "emergencyNumbers") {
                if (!official(host) || !primaryId.matches(Regex("em-[0-9]+"))) return null
                val number = primaryId.removePrefix("em-")
                if (normalized.values.any { v -> Regex("[0-9]{3,}").findAll(v as String).any { it.value != number } }) return null
            }
            if (kind in metroSourceKinds && !official(host) && !mobilityCairo(host)) return null
            if (kind == "metroSubscription" && normalized["price"]?.let { !metroPrice.matches(it as String) } == true) return null
            if (kind == "holidayRow") {
                if (!official(host) || runCatching { LocalDate.parse(primaryId) }.isFailure || !normalized.containsKey("closes")) return null
            }
            if (kind == "vaccineEvidenceNote" && !edaEgypt(host)) return null
            if (normalized.containsKey("url") && validHttps(normalized["url"] as? String) == null) return null

            return ContentOverride(kind, primaryId, secondaryId, normalized, ContentSource(url, date), keys)
        }

        // Same stable FNV-1a identifiers as web appContent.js and schoolContent.js.
        private fun fnv(text: String): String {
            var h = 0x811c9dc5u
            for (c in text) h = (h xor c.code.toUInt()) * 0x01000193u
            return h.toString(16)
        }
        fun schoolDocumentId(label: String, serviceId: String?, index: Int): String =
            "doc-$index-${fnv(MiniJson.write(listOf(label, serviceId?.takeIf { it.isNotEmpty() })))}"
        fun schoolPortalId(url: String): String = "sp-${fnv(url).padStart(8, '0')}"
        fun metroSubscriptionId(group: String, label: String): String = "ms-${fnv("$group|$label").padStart(8, '0')}"
    }
}
