package eg.rafeeq.app.share

/**
 * Useful-result sharing (Ahmed, 2026-12-17): a result the person already has on
 * screen — prayer times, a service's papers, a train/metro trip, a product
 * verdict — leaves the app as one clean branded image plus a short text, both
 * carrying the generic download link. Public data only: what the result itself
 * shows, never checklist ticks, saved trips, device location, account data or
 * referral codes. The builders are pure so the exact words on the card are
 * unit-tested; rendering lives in ShareCardImage.
 */
object ShareCards {
    /** The app's own link on every card: the canonical site, never a personal URL. */
    const val DOWNLOAD_URL = "https://rafeeq-eg.pages.dev/"
    const val DOWNLOAD_HOST = "rafeeq-eg.pages.dev"
    const val MAX_ROWS = 9

    data class Row(val label: String, val value: String = "", val numbered: Boolean = false)

    data class Spec(
        val tag: String,
        val title: String,
        val subtitle: String = "",
        val rows: List<Row> = emptyList(),
        val footnote: String = "",
        val truncated: Boolean = false,
    ) {
        /** A card with no title or no rows is never rendered or shared. */
        val renderable: Boolean get() = title.isNotBlank() && rows.isNotEmpty()
    }

    private fun clean(value: String?, max: Int = 160): String {
        val text = (value ?: "").replace(Regex("\\s+"), " ").trim()
        return if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
    }

    private fun spec(tag: String, title: String, subtitle: String, rows: List<Row>, footnote: String): Spec {
        val kept = rows.map { Row(clean(it.label, 220), clean(it.value, 60), it.numbered) }
            .filter { it.label.isNotBlank() }
        return Spec(
            tag = clean(tag, 28),
            title = clean(title, 120),
            subtitle = clean(subtitle, 140),
            rows = kept.take(MAX_ROWS),
            footnote = clean(footnote, 200),
            truncated = kept.size > MAX_ROWS,
        )
    }

    /** times: label to already-formatted clock ("الفجر" to "05:12 ص"), in display order. */
    fun prayer(place: String, dateLabel: String, times: List<Pair<String, String>>): Spec = spec(
        tag = "مواقيت الصلاة",
        title = dateLabel.ifBlank { "مواقيت الصلاة النهاردة" },
        subtitle = place,
        rows = times.filter { it.second.isNotBlank() && it.second != "—" }
            .map { Row(it.first, it.second) },
        footnote = "المواعيد بتقريب الدقيقة، اتأكد من مسجد منطقتك.",
    )

    /** A service's papers as a numbered list; the person's own ticks never leave the device. */
    fun servicePapers(name: String, docs: List<String>, office: String = ""): Spec = spec(
        tag = "الأوراق المطلوبة",
        title = name,
        subtitle = office,
        rows = docs.mapIndexed { i, doc -> Row(doc, "${i + 1}", numbered = true) },
        footnote = "راجع الجهة الرسمية قبل ما تروح، الأوراق والرسوم بتتغير.",
    )

    fun train(
        no: String, from: String, to: String, dateLabel: String,
        depart: String, arrive: String, duration: String,
        classes: List<Pair<String, String>>,
    ): Spec {
        val rows = mutableListOf<Row>()
        if (depart.isNotBlank()) rows += Row("قيام", depart)
        if (arrive.isNotBlank()) rows += Row("وصول", arrive)
        if (duration.isNotBlank()) rows += Row("المدة", duration)
        classes.forEach { (label, fare) -> rows += Row(label, fare) }
        return spec(
            tag = "قطار",
            title = listOf("قطار $no".trim(), "$from ← $to").filter { it.isNotBlank() && it != "←" }
                .joinToString(" · "),
            subtitle = dateLabel,
            rows = rows,
            footnote = "المقاعد والأسعار ممكن تتغير، اتأكد وقت الحجز من موقع سكك حديد مصر.",
        )
    }

    fun metro(from: String, to: String, fare: String, stations: String, minutes: String, note: String): Spec {
        val rows = mutableListOf<Row>()
        if (fare.isNotBlank()) rows += Row("التذكرة", fare)
        if (stations.isNotBlank()) rows += Row("محطات المسار", stations)
        if (minutes.isNotBlank()) rows += Row("مدة تقديرية", minutes)
        if (note.isNotBlank()) rows += Row(note)
        return spec(
            tag = "مترو",
            title = "$from ← $to",
            subtitle = "مترو القاهرة الكبرى",
            rows = rows,
            footnote = "الأسعار والمواعيد استرشادية، اتأكد قبل ما تتحرك.",
        )
    }

    fun product(name: String, verdict: String, category: String, origin: String, alternatives: List<String>): Spec {
        val rows = mutableListOf<Row>()
        if (verdict.isNotBlank()) rows += Row("الحكم", verdict)
        if (category.isNotBlank()) rows += Row("التصنيف", category)
        if (origin.isNotBlank()) rows += Row("المنشأ", origin)
        alternatives.take(3).forEach { rows += Row("بديل", it) }
        return spec(
            tag = "دليل المنتجات",
            title = name,
            subtitle = "",
            rows = rows,
            footnote = "الحكم حسب بيانات رفيق وقت المشاركة، وممكن يتحدث.",
        )
    }

    /** The text that travels with the image: the result in words, then the download link. */
    fun shareText(spec: Spec): String {
        if (!spec.renderable) return ""
        val lines = mutableListOf("*${spec.title}* — رفيق")
        if (spec.subtitle.isNotBlank()) lines += spec.subtitle
        spec.rows.forEach { row ->
            lines += when {
                row.numbered -> "${row.value}. ${row.label}"
                row.value.isNotBlank() -> "${row.label}: ${row.value}"
                else -> row.label
            }
        }
        if (spec.truncated) lines += "والباقي جوه التطبيق"
        lines += "حمّل رفيق مجانًا: $DOWNLOAD_URL"
        return lines.joinToString("\n")
    }

    /** Safe cache file name for a card kind; never carries user text into a path. */
    fun fileName(kind: String): String =
        "rafeeq-" + kind.lowercase().replace(Regex("[^a-z0-9-]"), "").ifBlank { "card" } + ".png"
}
