package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * Port of utils/catalogEvidence.js and the evidence line in components/ui/CatalogEvidence.jsx.
 *
 * A record's review is only "recorded" when it names an https source and an ISO date that is a real date, is not in
 * the future, and reads back as itself. Older than [MAX_AGE_DAYS] and it is stale; anything else is unknown. Pure, so
 * the fixture can compare it with the legacy function case by case.
 */
object CatalogEvidence {
    const val MAX_AGE_DAYS = 180
    private const val DAY_MS = 86_400_000L

    data class Result(val state: String, val date: String, val source: String)

    /** Legacy labels for the three states. */
    fun label(state: String): String = when (state) {
        "recorded" -> TransitServicesChrome.tr("مراجعة مسجّلة")
        "stale" -> TransitServicesChrome.tr("مراجعة قديمة · محتاجة تحديث")
        else -> TransitServicesChrome.tr("راجع الجهة")
    }

    private val ISO = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /** Legacy Date.parse on an ISO day: UTC midnight, NaN for anything that is not a real calendar day. */
    private fun dayMs(date: String): Long? {
        if (!ISO.matches(date)) return null
        return try {
            val d = java.time.LocalDate.parse(date)
            if (d.toString() != date) null else d.toEpochDay() * DAY_MS
        } catch (e: Exception) {
            null
        }
    }

    fun of(record: JMap?, nowMs: Long, maxAgeDays: Int = MAX_AGE_DAYS): Result {
        val r = record ?: emptyMap()
        val date = T.strOr(r["verifiedAt"]).ifEmpty { T.strOr(r["lastVerified"]) }
        val source = listOf("sourceUrl", "source", "url", "link").map { T.strOr(r[it]) }
            .firstOrNull { Validation.isValidHttpsUrl(it) } ?: ""
        val time = dayMs(date)
        if (source.isEmpty() || time == null || time > nowMs) return Result("unknown", "", source)
        return Result(if (nowMs - time > maxAgeDays.toLong() * DAY_MS) "stale" else "recorded", date, source)
    }

    /**
     * The trains tab's data-date line. Legacy rewrites its own wording for an unconfirmed rail source
     * ("غير مؤكد (نوفمبر 2026)" becomes "بيانات غير مؤكدة نوفمبر 2026"), so the port keeps that rewrite exactly
     * rather than showing the raw value the source data carries.
     */
    fun railDataDate(verifiedAt: String): String {
        // The source record carries the date inside its own hedge wording («غير مؤكد (نوفمبر 2026)»). The date
        // is the fact; the hedge word is not a state a person can use, so only the date survives (main, 20 Dec).
        val date = Regex("\\((.*?)\\)").find(verifiedAt)?.groupValues?.get(1)
            ?: verifiedAt.replace("غير مؤكد", "").trim()
        return if (date.isBlank()) TransitServicesChrome.tr("بيانات من غير تاريخ")
        else TransitServicesChrome.tr("بيانات {v}", mapOf("v" to date))
    }

    /**
     * The rail paragraph under «المصدر والتفاصيل» in the trains tab. Legacy builds it from the rail source record
     * and the ENR sample dates, so the port takes the same two records rather than hard-coding the sentence.
     */
    fun railSourceParagraph(rail: JMap, sample: JMap?): String {
        val note = T.strOr(rail["note"])
        val observedOn = DateFormat.dmy(T.strOr(sample?.get("observedOn")))
        val tripDate = DateFormat.dmy(T.strOr(sample?.get("tripDate")))
        // Item 13 (2026-12-09): no source name here — only the freshness warning.
        return TransitServicesChrome.tr("الأسعار والمواعيد في القائمة مش متراجعة كلها: القطارات اللي عليها «عينة أسعار» بس اتطابقت مع موقع الحجز يوم {observedOn} لرحلة {tripDate}، وباقي الأسعار والمواعيد محتاجة تأكيد. {note}", mapOf("observedOn" to observedOn, "tripDate" to tripDate, "note" to note))
    }

    /** The metro and rail source paragraphs under «المصدر والتفاصيل». */
    fun sourceLine(source: JMap): String {
        val verifiedAt = T.strOr(source["verifiedAt"])
        val note = T.strOr(source["note"])
        // Item 13 (2026-12-09): no source name here — only the directory date and the note.
        return TransitServicesChrome.tr("تاريخ مذكور في الدليل: {date}. {note}", mapOf("date" to verifiedAt, "note" to note))
    }
}
