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
        val english: Boolean = false,
        // Only a card that carries availability promises it: prayer times and papers never do.
        val followAvailability: Boolean = false,
        // Explicit text-only share can retain every source row while image keeps its bounded layout.
        val textRows: List<Row> = rows,
        val textTitle: String = title,
        val textSubtitle: String = subtitle,
        val textFootnote: String = footnote,
    ) {
        /** A card with no title or no rows is never rendered or shared. */
        val renderable: Boolean get() = title.isNotBlank() && rows.isNotEmpty()
    }

    private fun normalized(value: String?): String = (value ?: "").replace(Regex("\\s+"), " ").trim()

    private fun clean(value: String?, max: Int = 160): String {
        val text = normalized(value)
        return if (text.length <= max) text else text.take(max - 1).trimEnd() + "…"
    }

    private fun spec(tag: String, title: String, subtitle: String, rows: List<Row>, footnote: String, english: Boolean = false, followAvailability: Boolean = false): Spec {
        val kept = rows.map { Row(clean(it.label, 220), clean(it.value, 60), it.numbered) }
            .filter { it.label.isNotBlank() }
        return Spec(
            tag = clean(tag, 28),
            title = clean(title, 120),
            subtitle = clean(subtitle, 140),
            rows = kept.take(MAX_ROWS),
            footnote = clean(footnote, 200),
            truncated = kept.size > MAX_ROWS || normalized(title).length > 120 ||
                normalized(subtitle).length > 140 || normalized(footnote).length > 200 ||
                rows.any { normalized(it.label).length > 220 || normalized(it.value).length > 60 },
            english = english,
            followAvailability = followAvailability,
            textRows = rows.map { Row(normalized(it.label), normalized(it.value), it.numbered) }.filter { it.label.isNotBlank() },
            textTitle = normalized(title), textSubtitle = normalized(subtitle), textFootnote = normalized(footnote),
        )
    }

    /** times: label to already-formatted clock ("الفجر" to "05:12 ص"), in display order. */
    fun prayer(place: String, dateLabel: String, times: List<Pair<String, String>>, english: Boolean = false): Spec = spec(
        tag = if (english) "Prayer times" else "مواقيت الصلاة",
        title = dateLabel.ifBlank { if (english) "Prayer times today" else "مواقيت الصلاة النهاردة" },
        subtitle = place,
        rows = times.filter { it.second.isNotBlank() && it.second != "—" }
            .map { Row(it.first, it.second) },
        footnote = if (english) "Times are to the nearest minute, check with a mosque in your area." else "المواعيد بتقريب الدقيقة، اتأكد من مسجد منطقتك.",
        english = english,
    )

    /** A service's papers as a numbered list; the person's own ticks never leave the device. */
    fun servicePapers(name: String, docs: List<String>, office: String = "", english: Boolean = false): Spec = spec(
        // Researched papers stay Arabic verbatim; EN chrome labels them
        // as Arabic source instead of inventing a translation.
        tag = if (english) "Documents (Arabic source)" else "الأوراق المطلوبة",
        title = name,
        subtitle = office,
        rows = docs.mapIndexed { i, doc -> Row(doc, "${i + 1}", numbered = true) },
        footnote = if (english) {
            "Check with the official authority before you go; documents and fees change. List shown in Arabic as researched."
        } else {
            "راجع الجهة الرسمية قبل ما تروح، الأوراق والرسوم بتتغير."
        },
        english = english,
    )

    fun train(
        no: String, from: String, to: String, dateLabel: String,
        depart: String, arrive: String, duration: String,
        classes: List<Pair<String, String>>,
        english: Boolean = false,
    ): Spec {
        val rows = mutableListOf<Row>()
        if (depart.isNotBlank()) rows += Row(if (english) "Departure" else "قيام", depart)
        if (arrive.isNotBlank()) rows += Row(if (english) "Arrival" else "وصول", arrive)
        if (duration.isNotBlank()) rows += Row(if (english) "Duration" else "المدة", duration)
        classes.forEach { (label, fare) -> rows += Row(label, fare) }
        return spec(
            tag = if (english) "Train" else "قطار",
            title = listOf((if (english) "Train $no" else "قطار $no").trim(), "$from ← $to").filter { it.isNotBlank() && it != "←" }
                .joinToString(" · "),
            subtitle = dateLabel,
            rows = rows,
            footnote = if (english) "Seats and prices can change, confirm on the Egyptian Railways site when you book." else "المقاعد والأسعار ممكن تتغير، اتأكد وقت الحجز من موقع سكك حديد مصر.",
            english = english,
            followAvailability = true,
        )
    }

    fun metro(from: String, to: String, fare: String, stations: String, minutes: String, note: String, english: Boolean = false): Spec {
        val rows = mutableListOf<Row>()
        if (fare.isNotBlank()) rows += Row(if (english) "Ticket" else "التذكرة", fare)
        if (stations.isNotBlank()) rows += Row(if (english) "Route stations" else "محطات المسار", stations)
        if (minutes.isNotBlank()) rows += Row(if (english) "Estimated time" else "مدة تقديرية", minutes)
        if (note.isNotBlank()) rows += Row(note)
        return spec(
            tag = if (english) "Metro" else "مترو",
            title = "$from ← $to",
            subtitle = if (english) "Greater Cairo Metro" else "مترو القاهرة الكبرى",
            rows = rows,
            footnote = if (english) "Prices and times are indicative, confirm before you set off." else "الأسعار والمواعيد استرشادية، اتأكد قبل ما تتحرك.",
            english = english,
        )
    }

    fun product(name: String, verdict: String, category: String, origin: String, alternatives: List<String>, english: Boolean = false): Spec {
        val rows = mutableListOf<Row>()
        // A product with no settled verdict shares no verdict line AND no
        // verdict footnote: the footnote used to print «الحكم حسب بيانات رفيق
        // وقت المشاركة» under a card that carried no verdict at all, which
        // reads as a verdict by implication (Muse, 2026-12-19, item 11).
        val hasVerdict = verdict.isNotBlank()
        if (hasVerdict) rows += Row(if (english) "Verdict" else "الحكم", verdict)
        if (category.isNotBlank()) rows += Row(if (english) "Category" else "التصنيف", category)
        // Origin/alternative values are Arabic record data: labelled, not translated.
        if (origin.isNotBlank()) rows += Row(if (english) "Origin (Arabic source)" else "المنشأ", origin)
        alternatives.take(3).forEach { rows += Row(if (english) "Alternative (Arabic source)" else "بديل", it) }
        return spec(
            tag = if (english) "Product guide" else "دليل المنتجات",
            title = name,
            subtitle = "",
            rows = rows,
            // EN footnote carries the hedge so "Not boycotted" never
            // travels as an unqualified clean bill.
            footnote = when {
                !hasVerdict -> if (english) "Data from Rafeeq's product guide at share time; it may change."
                               else "البيانات من دليل رفيق وقت المشاركة، وممكن تتحدث."
                english -> "Verdict from Rafeeq data at share time; it may change. " +
                    "Not being on the boycott list doesn't mean it isn't boycotted."
                else -> "الحكم حسب بيانات رفيق وقت المشاركة، وممكن يتحدث."
            },
            english = english,
        )
    }

    /**
     * The text that travels WITH the image (Ahmed, 19 Dec): one line and the link, nothing else.
     *
     * The image already carries the date, the place, every time and the download button. Repeating them underneath it
     * made the same card arrive twice in one message, and the repeat is what he objected to — not the words in it.
     * So this is «مواقيت الصلاة النهاردة — القاهرة», then the link on a line of its own where nothing can break it.
     *
     * [full] keeps the old text for the paths that send TEXT ONLY, where there is no image to carry anything.
     */
    fun shareText(spec: Spec, withImage: Boolean = true): String {
        if (!spec.renderable) return ""
        if (withImage) {
            // The prayer card is the one that arrives as an image with times on it, so its line names the card and the
            // place and nothing else. Any other card names itself by its title. The date never appears here: the
            // picture carries it.
            val isPrayer = spec.tag.contains("مواقيت") || spec.tag.contains("Prayer")
            val head = when {
                isPrayer && spec.english -> "Prayer times today"
                isPrayer -> "مواقيت الصلاة النهاردة"
                else -> spec.title
            }
            val place = spec.subtitle.takeIf { it.isNotBlank() && isPrayer }
            return (if (place != null) "$head — $place" else head) + "\n" + DOWNLOAD_URL
        }
        val lines = mutableListOf("*${spec.title}* — " + if (spec.english) "Rafeeq" else "رفيق")
        if (spec.subtitle.isNotBlank()) lines += spec.subtitle
        spec.rows.forEach { row ->
            lines += when {
                row.numbered -> "${row.value}. ${row.label}"
                row.value.isNotBlank() -> "${row.label}: ${row.value}"
                else -> row.label
            }
        }
        if (spec.truncated) lines += if (spec.english) "and the rest is in the app" else "والباقي جوه التطبيق"
        if (spec.footnote.isNotBlank()) lines += spec.footnote
        lines += if (spec.english) "Download Rafeeq free: $DOWNLOAD_URL" else "حمّل رفيق مجانًا: $DOWNLOAD_URL"
        return lines.joinToString("\n")
    }

    /** Explicit text-only action: full sourced rows, qualifiers and plain canonical link, no image clipping. */
    fun textOnly(spec: Spec): String {
        if (!spec.renderable) return ""
        val lines = mutableListOf(spec.textTitle + " — " + if (spec.english) "Rafeeq" else "رفيق")
        if (spec.textSubtitle.isNotBlank()) lines += spec.textSubtitle
        spec.textRows.forEach { row ->
            lines += when {
                row.numbered -> "${row.value}. ${row.label}"
                row.value.isNotBlank() -> "${row.label}: ${row.value}"
                else -> row.label
            }
        }
        if (spec.textFootnote.isNotBlank()) lines += spec.textFootnote
        lines += if (spec.english) "Rafeeq · Google Play — check availability: $DOWNLOAD_URL"
                 else "رفيق • Google Play — تابع التوفر: $DOWNLOAD_URL"
        return lines.joinToString("\n")
    }

    /** Safe cache file name for a card kind; never carries user text into a path. */
    fun fileName(kind: String): String =
        "rafeeq-" + kind.lowercase().replace(Regex("[^a-z0-9-]"), "").ifBlank { "card" } + ".png"
}
