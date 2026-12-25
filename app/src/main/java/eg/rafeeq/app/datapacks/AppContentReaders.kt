package eg.rafeeq.app.datapacks

import eg.rafeeq.app.services.ServiceVariant
import eg.rafeeq.app.services.ServiceFee
import eg.rafeeq.app.schools.ui.SchoolsFlows
import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.T

/** Typed overlays at the actual native rendering boundaries. Keep base identity/order and
 * all absent fields. Unsupported kinds never affect these readers. */
object AppContentReaders {
    fun variant(base: ServiceVariant?, serviceId: String, content: AppContent): ServiceVariant? {
        if (base == null || base.goto != null) return base
        val detail = content.row("variants", serviceId, base.id)
        val logistics = content.row("variantLogistics", serviceId, base.id)
        if (detail == null && logistics == null) return base
        // Safe reads, never casts (main, 25 Dec): a published row with no `price`, or with a number where a string
        // was expected, used to throw ClassCastException while the service screen was opening - a bad row in a
        // datapack took the whole page down. A row that is not a map is skipped, and a row without a label has
        // nothing to show, so it is skipped too; everything else falls back to an empty string and the row still
        // renders with its state, which is the part that tells the person the price is not confirmed.
        val fees = (logistics?.patch?.get("fees") as? List<*>)?.mapNotNull { raw ->
            val row = raw as? Map<*, *> ?: return@mapNotNull null
            val label = (row["label"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val state = row["state"] as? String ?: ""
            // Never expose an unconfirmed/conflicting price as a verified amount.
            ServiceFee(label, (row["price"] as? String)?.takeIf { state == "current" },
                state, sourceDate = logistics!!.source.date, sourceUrl = logistics!!.source.url)
        }
        return base.copy(
            name = detail?.text("name") ?: base.name,
            docs = detail?.strings("docs") ?: base.docs,
            steps = detail?.strings("steps") ?: base.steps,
            note = detail?.text("note") ?: base.note,
            online = logistics?.text("online") ?: base.online,
            duration = logistics?.text("duration") ?: base.duration,
            fees = fees ?: base.fees,
            feeUnpublished = if (fees != null) false else base.feeUnpublished,
            publishedFees = fees != null,
            publishedName = detail?.text("name") != null,
            contentSources = listOfNotNull(detail?.source, logistics?.source).distinct(),
        )
    }

    fun schoolFlow(base: SchoolsFlows.Flow, content: AppContent): SchoolsFlows.Flow {
        val row = content.row("schoolFlow", base.id)
        val docs = base.docs.mapIndexed { index, doc ->
            val id = AppContent.schoolDocumentId(doc.label, doc.serviceId, index)
            val hit = content.row("schoolDocument", base.id, id) ?: return@mapIndexed doc
            // schoolDocument has required text/classification; the web editor omits serviceId
            // when it explicitly selects "no linked service". Never turn guidance into a checkbox.
            doc.copy(label = hit.text("text") ?: doc.label,
                serviceId = hit.text("serviceId"), classification = hit.text("classification") ?: doc.classification,
                contentSource = hit.source)
        }
        return base.copy(age = row?.text("age") ?: base.age, steps = row?.strings("steps") ?: base.steps,
            docs = docs, contentSource = row?.source ?: base.contentSource)
    }

    fun schoolPortals(base: List<SchoolsFlows.Portal>, content: AppContent): List<SchoolsFlows.Portal> =
        base.map { portal ->
            val hit = content.row("schoolPortal", AppContent.schoolPortalId(portal.url)) ?: return@map portal
            val replacement = hit.text("url")
            // Preserve the web editor's link rule: government HTTPS or the existing official host.
            if (replacement != null) {
                val uri = runCatching { java.net.URI(replacement) }.getOrNull()
                val host = uri?.host?.lowercase(java.util.Locale.ROOT)
                val oldHost = runCatching { java.net.URI(portal.url).host?.lowercase(java.util.Locale.ROOT) }.getOrNull()
                if (!"https".equals(uri?.scheme, ignoreCase = true) || uri?.userInfo != null ||
                    host == null || !(host == "gov.eg" || host.endsWith(".gov.eg") || host == oldHost)) return@map portal
            }
            portal.copy(name = hit.text("name") ?: portal.name, url = replacement ?: portal.url, contentSource = hit.source)
        }

    data class EmergencyText(val name: String, val number: String, val description: String, val source: ContentSource? = null)
    fun emergency(base: EmergencyText, content: AppContent): EmergencyText {
        val id = "em-${base.number.filter { it in '0'..'9' }}"
        val hit = content.row("emergencyNumbers", id) ?: return base
        return base.copy(name = hit.text("name") ?: base.name, description = hit.text("note") ?: base.description, source = hit.source)
    }

    fun metroSubscriptions(base: List<JMap>, content: AppContent): List<JMap> = base.map { group ->
        val groupName = T.strOr(group["group"])
        val items = T.jmaps(group["items"]).map rowMap@ { row ->
            val hit = content.row("metroSubscription", AppContent.metroSubscriptionId(groupName, T.strOr(row["label"])))
                ?: return@rowMap row
            row + hit.patch + ("appContentSource" to hit.source)
        }
        group + ("items" to items)
    }
}
