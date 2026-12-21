package eg.rafeeq.app.datapacks

import eg.rafeeq.app.transit.MiniJson
import java.net.URI
import java.time.LocalDate
import java.time.ZoneId

/** The dashboard publishes a complete list of partial overrides, not replacement catalogues.
 * Unsupported kinds are deliberately ignored; supported rows are validated before installation.
 * No identities are created and no base row is removed by these six readers. */
data class ContentSource(val url: String, val date: String)
data class ContentOverride(val kind: String, val id: String, val rowId: String?, val patch: Map<String, Any?>, val source: ContentSource) {
    fun text(key: String): String? = patch[key] as? String
    fun strings(key: String): List<String>? = (patch[key] as? List<*>)?.map { it as String }
}

class AppContent private constructor(private val rows: List<ContentOverride>, val rejected: Int = 0) {
    fun row(kind: String, id: String, rowId: String? = null): ContentOverride? =
        rows.lastOrNull { it.kind == kind && it.id == id && it.rowId == rowId }

    /**
     * A document that parsed but had every row refused is a damaged publish, not an empty one: installing it would
     * replace the last good overrides with nothing, which is worse than refusing the publish. The web refuses to
     * store exactly this document (appContent.js appContentRefused), and this is that rule on the install path.
     * An explicitly empty document is a real publication and is not refused.
     */
    fun refused(): Boolean = rows.isEmpty() && rejected > 0

    companion object {
        val EMPTY = AppContent(emptyList())
        private val keys = mapOf(
            "variants" to setOf("name", "docs", "steps", "note"),
            "variantLogistics" to setOf("online", "duration", "fees"),
            "schoolFlow" to setOf("age", "steps"),
            "schoolDocument" to setOf("text", "classification", "serviceId"),
            "emergencyNumbers" to setOf("name", "note"),
            "metroSubscription" to setOf("price", "note"),
        )
        private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")
        private val badText = Regex("<[^>]*>|javascript:|data:text|[٠-٩۰-۹]", RegexOption.IGNORE_CASE)
        private val feeStates = setOf("current", "unconfirmed", "undated", "conflict", "reported", "not_published")
        private val pricePattern = Regex("(?:0|[1-9]\\d{0,6})(?:\\.\\d{1,2})?")
        private val metroPrice = Regex("\\d{1,5}(?:\\.\\d{1,2})?(?: ?[–-] ?\\d{1,5}(?:\\.\\d{1,2})?)? ج")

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
        fun parse(text: String?, today: LocalDate = LocalDate.now(ZoneId.of("Africa/Cairo"))): AppContent? {
            val root = obj(MiniJson.parse(text ?: return null)) ?: return null
            val doc = if (root.containsKey("document")) obj(root["document"]) ?: return null else root
            if ((doc["schemaVersion"] as? Number)?.toDouble() != 1.0) return null
            val input = doc["items"] as? List<*> ?: return null
            if (input.size > 500) return null
            // One bad row costs that row, not the document. A supported row the validator refuses used to null the
            // whole document here, so a publish the site accepted (it drops the row on its own, appContent.js
            // filter(Boolean)) installed nothing on the device and every override vanished without a signal. The
            // document is still refused whole for the document-level faults above - a schemaVersion that is not 1,
            // an items that is not a list, more than 500 rows - and never for one row's shape.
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
            val fields = keys[kind] ?: return null
            val variant = kind == "variants" || kind == "variantLogistics"
            val id = (item[if (variant) "serviceId" else "itemId"] as? String)?.takeIf(idPattern::matches) ?: return null
            val rowId = if (variant || kind == "schoolDocument")
                (item[if (variant) "variantId" else "rowId"] as? String)?.takeIf(idPattern::matches) ?: return null else null
            val url = item["sourceUrl"] as? String ?: return null
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            val host = uri.host?.lowercase() ?: return null
            if (!uri.scheme.equals("https", true) || uri.userInfo != null) return null
            val date = item["sourceDate"] as? String ?: return null
            val parsedDate = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
            if (parsedDate.toString() != date || parsedDate > today) return null
            val patch = obj(item["patch"]) ?: return null
            if (patch.isEmpty() || !fields.containsAll(patch.keys)) return null
            val normalized = linkedMapOf<String, Any?>()
            for ((key, value) in patch) {
                normalized[key] = when (key) {
                    "docs", "steps" -> {
                        val list = value as? List<*> ?: return null
                        if (list.isEmpty() || list.size > 20) return null
                        list.map { clean(it) ?: return null }
                    }
                    "fees" -> {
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
                    else -> clean(value) ?: return null
                }
            }
            if (kind == "schoolDocument") {
                if (normalized["text"] == null || normalized["classification"] !in setOf("document", "guidance")) return null
                if (normalized["classification"] == "guidance" && normalized.containsKey("serviceId")) return null
                if (normalized["serviceId"]?.let { !idPattern.matches(it as String) } == true) return null
            }
            if (kind == "emergencyNumbers") {
                if (!official(host) || !id.matches(Regex("em-[0-9]+"))) return null
                val number = id.removePrefix("em-")
                if (normalized.values.any { v -> Regex("[0-9]{3,}").findAll(v as String).any { it.value != number } }) return null
            }
            if (kind == "metroSubscription") {
                if (!official(host) && host != "mobilitycairo.com" && !host.endsWith(".mobilitycairo.com")) return null
                if (normalized["price"]?.let { !metroPrice.matches(it as String) } == true) return null
            }
            return ContentOverride(kind, id, rowId, normalized, ContentSource(url, date))
        }

        // Same stable FNV-1a identifiers as web appContent.js and schoolContent.js.
        private fun fnv(text: String): String {
            var h = 0x811c9dc5u
            for (c in text) h = (h xor c.code.toUInt()) * 0x01000193u
            return h.toString(16)
        }
        fun schoolDocumentId(label: String, serviceId: String?, index: Int): String =
            "doc-$index-${fnv(MiniJson.write(listOf(label, serviceId?.takeIf { it.isNotEmpty() })))}"
        fun metroSubscriptionId(group: String, label: String): String = "ms-${fnv("$group|$label").padStart(8, '0')}"
    }
}
