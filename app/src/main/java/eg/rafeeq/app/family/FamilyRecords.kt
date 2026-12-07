package eg.rafeeq.app.family

/** Family.jsx:276-286 (growth and labs) and the printed-range flag on a lab row. */
object FamilyRecords {

    const val BELOW = "أقل من المرجع"
    const val ABOVE = "أعلى من المرجع"

    /** A measurement needs a weight or a height; both blank records nothing. */
    fun addGrowth(memberId: String, date: String, w: String, h: String, head: String, id: String): GrowthEntry? {
        if (w.isBlank() && h.isBlank()) return null
        return GrowthEntry(
            id = id,
            memberId = memberId,
            date = date,
            w = w.trim().toDoubleOrNull() ?: 0.0,
            h = h.trim().toDoubleOrNull() ?: 0.0,
            head = head.trim().toDoubleOrNull() ?: 0.0
        )
    }

    /** A lab row needs a name and a value; the reference range is whatever the report printed. */
    fun addLab(
        memberId: String,
        name: String,
        value: String,
        min: String,
        max: String,
        date: String,
        center: String,
        note: String,
        photo: String,
        id: String
    ): LabEntry? {
        if (name.isBlank() || value.isBlank()) return null
        return LabEntry(
            id = id,
            memberId = memberId,
            name = name.trim(),
            value = value.trim(),
            min = min.trim(),
            max = max.trim(),
            date = date,
            center = center.trim(),
            note = note.trim(),
            photo = photo
        )
    }

    /**
     * The whole labs list is stored as one string, so report photos share a single budget rather than one each.
     * A 520px report photo at 0.72 comes out at 40 to 47 KiB of JPEG, which is 53 to 62 thousand characters as a
     * data URL, so this budget holds about thirteen photos and leaves the rest of the document room to grow.
     */
    const val PHOTO_BUDGET_CHARS = 800_000

    /** How much of the budget the stored photos already take. */
    fun photoChars(labs: List<LabEntry>): Int = labs.sumOf { it.photo.length }

    /** True when [candidate] still fits next to what is already stored. */
    fun canAttachPhoto(labs: List<LabEntry>, candidate: String): Boolean =
        photoChars(labs) + candidate.length <= PHOTO_BUDGET_CHARS

    /**
     * The legacy screen only says whether the recorded value sits outside the range the lab printed.
     * It never calls a result normal or abnormal beyond that, and it never suggests anything.
     */
    fun labFlag(lab: LabEntry): String {
        // parseReportNumber, not toDoubleOrNull: a value typed on an Arabic keyboard as «١٢» is a number, and the
        // old call answered "no flag" for it, so the screen said nothing about a result it should have judged.
        val value = FamilyChartGeometry.parseReportNumber(lab.value) ?: return ""
        val min = FamilyChartGeometry.parseReportNumber(lab.min)
        val max = FamilyChartGeometry.parseReportNumber(lab.max)
        return when {
            min != null && value < min -> BELOW
            max != null && value > max -> ABOVE
            else -> ""
        }
    }

    /** The newest [limit] measurements, oldest first, which is how the legacy chart draws them. */
    fun growthSeries(entries: List<GrowthEntry>, limit: Int = 8): List<GrowthEntry> =
        entries.take(limit).reversed()

    /**
     * One point of the weight chart, in the units the chart draws in: legacy's 300 by 105 box, oldest first.
     * [label] is the weight as the chart prints it above the dot, [dayLabel] the month and day below it.
     */
    data class WeightPoint(val date: String, val w: Double, val x: Float, val y: Float, val label: String, val dayLabel: String)

    /**
     * The chart geometry from Family.jsx:618-632, kept out of the composable so it can be tested.
     *
     * Legacy plots the newest eight measurements oldest first: x runs 20 to 280 across the box, and
     * y = 78 - ((w - min) / span) * 56, so a heavier measurement sits higher on the screen (smaller y).
     */
    fun weightChart(entries: List<GrowthEntry>): List<WeightPoint> {
        if (entries.size < 2) return emptyList()
        val values = entries.map { it.w }
        val minValue = maxOf(0.0, (values.minOrNull() ?: 0.0) * 0.85)
        val maxValue = maxOf(minValue + 0.5, (values.maxOrNull() ?: 1.0) * 1.08)
        val span = maxOf(0.5, maxValue - minValue)
        return entries.mapIndexed { index, entry ->
            WeightPoint(
                date = entry.date,
                w = entry.w,
                x = (20.0 + index * (260.0 / (entries.size - 1))).toFloat(),
                y = (78.0 - ((entry.w - minValue) / span) * 56.0).toFloat(),
                label = if (entry.w < 2) Math.round(entry.w * 1000).toString() + "جم" else entry.w.toString() + "ك",
                dayLabel = entry.date.takeLast(5)
            )
        }
    }

    /** The WHO row closest to the child's age in months (Family.jsx:305). Ties keep the earlier row. */
    fun whoRef(months: Int, rows: List<WhoRow> = FamilyWho.ROWS): WhoRow? =
        rows.minByOrNull { Math.abs(it.m - months) }
}
