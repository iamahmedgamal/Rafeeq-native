package eg.rafeeq.app.family

/** A parsed age label, in months, half-open: [from, to). */
data class AgeRange(val from: Int, val to: Int)

/**
 * The Q&A age filter.
 *
 * Legacy (Family.jsx:337) compares label strings: `qaAge==='الكل'||q.age===qaAge`. That leaves every row whose
 * label is not one of the seven chip strings reachable only under الكل, because the data already carries ranges
 * like "0–12 شهر" that no chip spells the same way. The port compares the ranges instead: a row shows under a
 * chip when the two month ranges overlap. This is a deliberate change from legacy, not parity, and the reason is
 * that label equality was the wrong comparison for data that is already ranges.
 *
 * A label that cannot be read as a range is not dropped silently: such a row shows under الكل only, and
 * [unparsed] names it so the report can.
 */
object FamilyGuidesFilter {

    /** The whole-list chip. A row labelled with it applies to every age. */
    const val ALL_LABEL: String = "الكل"

    /** Any of the dash characters the data uses: "0-12 شهر", "0–12 شهر". */
    private val LABEL = Regex("""^(\d+)\s*[-\u2013\u2014]\s*(\d+)\s*(شهور|شهر|سنوات|سنة|سنه)$""")

    /** From birth to every age, for the rows that carry no age limit. */
    val EVERY_AGE = AgeRange(0, Int.MAX_VALUE)

    fun parseAge(label: String): AgeRange? {
        val text = label.trim()
        if (text == ALL_LABEL) return EVERY_AGE
        val match = LABEL.matchEntire(text) ?: return null
        val (from, to, unit) = match.destructured
        val months = if (unit == "سنوات" || unit == "سنة" || unit == "سنه") 12 else 1
        return AgeRange(from.toInt() * months, to.toInt() * months)
    }

    /** Half-open overlap, so a row ending at 12 months does not also fall under a 1-3 سنوات chip. */
    fun overlaps(a: AgeRange, b: AgeRange): Boolean = a.from < b.to && b.from < a.to

    /** A row with no age limit: it is relevant to every chip, so it must not lead the list under a narrow one. */
    fun isGeneral(row: QaGuide): Boolean = row.age.trim() == ALL_LABEL

    /**
     * The rows the chip keeps, in the order a parent should read them: the rows written for that age first, in
     * legacy order, and the rows that carry no age limit after them. [sortedBy] is stable, so the legacy order
     * survives inside both groups.
     */
    fun filterQa(items: List<QaGuide> = FamilyGuides.QA, age: String, query: String = ""): List<QaGuide> {
        val chip = parseAge(age)
        val needle = query.trim()
        return items.filter { row ->
            val rowAge = parseAge(row.age)
            val ageOk = chip == null || (rowAge != null && overlaps(rowAge, chip))
            ageOk && (needle.isEmpty() || row.q.contains(needle) || row.a.contains(needle))
        }.sortedBy { if (isGeneral(it)) 1 else 0 }
    }

    /** Rows whose label is not a range: they show under الكل only, and this list is what the report names. */
    fun unparsed(items: List<QaGuide> = FamilyGuides.QA): List<QaGuide> =
        items.filter { it.age.trim() != ALL_LABEL && parseAge(it.age) == null }
}
