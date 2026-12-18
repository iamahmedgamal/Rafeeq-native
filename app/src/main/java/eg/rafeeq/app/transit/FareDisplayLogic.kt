package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * Fare display with source + date — port of legacy `src/utils/fareDisplay.js`
 * (`SHOW_DATED_SOURCE_FARES = true`), tightened by Instinct's decision
 * (2026-12-11): a price prints only WITH its source and its date in the
 * same place the user sees it. No source or no date → no number.
 *
 * States:
 *  - [State.VERIFIED] staff-reviewed fare (`fareVerifiedAt`): amount +
 *    review date.
 *  - [State.DATED_SOURCE] published price from a dated source document
 *    («السعر المنشور في المصدر»): amount + source name + the document's
 *    date or the day it was read, labelled as which. Never dressed up as
 *    a confirmed current fare — official fares are often not what
 *    drivers charge.
 *  - [State.UNVERIFIED] fare text exists but carries no dated source
 *    (or is not an amount): label only, never a number.
 *  - [State.UNPUBLISHED] no fare text at all.
 *
 * Legacy allowed a fare with its own document to print with no date
 * (`dateMissing`); this port does not — both source and date are
 * required. In the current catalog that changes nothing: every public
 * fare row carries `source` + `reviewedAt`.
 *
 * Withheld amounts (`fareWithheld`) are never read here: legacy withheld
 * them deliberately, and the fare field on those rows is empty or
 * «حسب التعريفة», so they fall into UNPUBLISHED/UNVERIFIED by shape.
 */
object FareDisplayLogic {

    enum class State { VERIFIED, DATED_SOURCE, UNVERIFIED, UNPUBLISHED }

    /** Which day [Display.date] is; the label follows the kind alone. */
    enum class DateKind { REVIEW, DOCUMENT, READ, NONE }

    data class Display(
        val state: State,
        /** Amount text when it prints; the honest label otherwise. */
        val label: String,
        /** Source name as the user reads it; empty when nothing prints. */
        val sourceName: String = "",
        /** Source URL when the row carries one; empty otherwise. */
        val sourceUrl: String = "",
        /** ISO date (yyyy-MM-dd) belonging to the source; empty if none. */
        val date: String = "",
        val dateKind: DateKind = DateKind.NONE,
    ) {
        val printsAmount: Boolean get() = state == State.VERIFIED || state == State.DATED_SOURCE

        /**
         * The source+date line that must sit with the amount, e.g.
         * «السعر المنشور في المصدر: محافظة القاهرة (cairo.gov.eg) ·
         * الوثيقة بتاريخ 12/03/2026». Empty when no amount prints.
         * [formatDate] renders the ISO date (Western digits).
         */
        fun sourceLine(formatDate: (String) -> String): String {
            if (!printsAmount || sourceName.isEmpty() || date.isEmpty()) return ""
            // The sentence is built as a dictionary key and filled after lookup, so the English screen reads English
            // while the source name — data — stays as it is (Ahmed's content rule).
            val day = when (dateKind) {
                DateKind.REVIEW -> TransitServicesChrome.tr("مراجعة {date}", mapOf("date" to formatDate(date)))
                DateKind.DOCUMENT -> TransitServicesChrome.tr("الوثيقة بتاريخ {date}", mapOf("date" to formatDate(date)))
                DateKind.READ -> TransitServicesChrome.tr("اتقرأت {date}", mapOf("date" to formatDate(date)))
                DateKind.NONE -> return ""
            }
            return if (state == State.VERIFIED) {
                TransitServicesChrome.tr("المصدر: {source} · {day}", mapOf("source" to sourceName, "day" to day))
            } else {
                TransitServicesChrome.tr("السعر المنشور في المصدر: {source} · {day}", mapOf("source" to sourceName, "day" to day))
            }
        }
    }

    private val NOT_AN_AMOUNT = Regex("غير مؤكد|غير معلن|غير متاح|حسب التعريفة")
    private val ISO_DATE = Regex("""\d{4}-\d{2}-\d{2}""")

    private fun str(row: JMap, key: String): String = T.trim(T.strOr(row[key]))
    private fun iso(value: String): String = if (ISO_DATE.matches(value)) value else ""
    private fun https(value: String): String = if (value.startsWith("https://")) value else ""

    /** Host of a source URL, www stripped — derived, never invented. */
    fun sourceHost(url: String): String =
        url.removePrefix("https://").removePrefix("http://")
            .substringBefore('/').removePrefix("www.").trim()

    /**
     * The date a fare prints belongs to the document the fare came from
     * (legacy `fareDate`): a fare with its own document uses
     * `fareSourceDocumentDate` and never borrows the route document's
     * `sourceDocumentDate`.
     */
    private fun fareDate(row: JMap): Pair<String, DateKind> {
        val fareSource = str(row, "fareSource")
        val routeSource = str(row, "source")
        if (fareSource.isNotEmpty() && routeSource.isNotEmpty() && fareSource != routeSource) {
            val own = iso(str(row, "fareSourceDocumentDate"))
            return if (own.isNotEmpty()) own to DateKind.DOCUMENT else "" to DateKind.NONE
        }
        val routeDoc = iso(str(row, "sourceDocumentDate"))
        if (routeDoc.isNotEmpty()) return routeDoc to DateKind.DOCUMENT
        val readAt = iso(str(row, "readAt"))
        if (readAt.isNotEmpty()) return readAt to DateKind.READ
        return "" to DateKind.NONE
    }

    /** Public-bus fare display (legacy PUBLIC_BUSES row shape). */
    fun publicFare(row: JMap): Display {
        val fare = str(row, "fare")
        if (fare.isEmpty()) return Display(State.UNPUBLISHED, TransitServicesChrome.tr("السعر غير منشور"))
        if (NOT_AN_AMOUNT.containsMatchIn(fare) || fare.none { it.isDigit() }) {
            return Display(State.UNVERIFIED, "الأجرة غير موثقة حالياً")
        }
        val sourceUrl = https(str(row, "fareSource").ifEmpty { str(row, "source") })
        val label = str(row, "fareSourceLabel")
        val sourceName = when {
            label.isNotEmpty() && sourceUrl.isNotEmpty() -> "$label (${sourceHost(sourceUrl)})"
            label.isNotEmpty() -> label
            sourceUrl.isNotEmpty() -> sourceHost(sourceUrl)
            else -> ""
        }
        val verifiedAt = iso(str(row, "fareVerifiedAt"))
        if (verifiedAt.isNotEmpty() && sourceName.isNotEmpty()) {
            return Display(State.VERIFIED, fare, sourceName, sourceUrl, verifiedAt, DateKind.REVIEW)
        }
        // Dated source: the day the document was read is the only date
        // some rows honestly have; it prints labelled as a read day.
        val readAt = iso(str(row, "reviewedAt"))
        if (readAt.isNotEmpty() && sourceUrl.isNotEmpty() && sourceName.isNotEmpty()) {
            val (docDate, docKind) = fareDate(row)
            // Prefer the fare document's own date when recorded; the
            // read day still travels in the row for provenance.
            return if (docDate.isNotEmpty()) {
                Display(State.DATED_SOURCE, fare, sourceName, sourceUrl, docDate, docKind)
            } else {
                Display(State.DATED_SOURCE, fare, sourceName, sourceUrl, readAt, DateKind.READ)
            }
        }
        val (date, kind) = fareDate(row)
        if (date.isNotEmpty() && sourceUrl.isNotEmpty() && sourceName.isNotEmpty()) {
            return Display(State.DATED_SOURCE, fare, sourceName, sourceUrl, date, kind)
        }
        return Display(State.UNVERIFIED, "الأجرة غير موثقة حالياً")
    }

    /**
     * Stand (MICROBUS_HUBS) fare display. Only the 12 `fareConfirmed`
     * hubs carry digit amounts, each with `verification.source` +
     * `checkedAt` + `sourceNote`; the other 65 fare texts are
     * «حسب التعريفة» (not an amount) and 7 hubs carry deliberately
     * withheld amounts that must never print. The hub blob is never
     * split per destination.
     */
    fun hubFare(hub: JMap): Display {
        val fare = str(hub, "fare")
        if (fare.isEmpty()) return Display(State.UNPUBLISHED, "الأجرة غير موثقة حالياً")
        // A hub blob may mix «حسب التعريفة» for external lines with real
        // internal amounts (Sheikh Zayed); only a fare that IS the phrase
        // (or carries no digit at all) is not an amount.
        if (fare == "حسب التعريفة" || fare.none { it.isDigit() }) {
            return Display(State.UNVERIFIED, "الأجرة غير موثقة حالياً")
        }
        if (hub["fareWithheld"] != null) return Display(State.UNVERIFIED, "الأجرة غير موثقة حالياً")
        @Suppress("UNCHECKED_CAST")
        val ver = hub["verification"] as? JMap
        val checkedAt = iso(if (ver != null) str(ver, "checkedAt") else "")
        val sourceNote = if (ver != null) str(ver, "sourceNote") else ""
        val source = if (ver != null) str(ver, "source") else ""
        val sourceUrl = https(if (ver != null) str(ver, "sourceUrl") else "")
        // The human-readable source is the note; the raw source code
        // (e.g. cairoRegional) is an internal key, not a name to print.
        val sourceName = sourceNote.ifEmpty { if (sourceUrl.isNotEmpty()) sourceHost(sourceUrl) else "" }
        val verifiedAt = iso(str(hub, "fareVerifiedAt"))
        if (verifiedAt.isNotEmpty() && sourceName.isNotEmpty()) {
            return Display(State.VERIFIED, fare, sourceName, sourceUrl, verifiedAt, DateKind.REVIEW)
        }
        if (hub["fareConfirmed"] == true && checkedAt.isNotEmpty() && sourceName.isNotEmpty() && source.isNotEmpty()) {
            return Display(State.DATED_SOURCE, fare, sourceName, sourceUrl, checkedAt, DateKind.READ)
        }
        return Display(State.UNVERIFIED, "الأجرة غير موثقة حالياً")
    }
}
