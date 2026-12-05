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
     * The legacy screen only says whether the recorded value sits outside the range the lab printed.
     * It never calls a result normal or abnormal beyond that, and it never suggests anything.
     */
    fun labFlag(lab: LabEntry): String {
        val value = lab.value.trim().toDoubleOrNull() ?: return ""
        val min = lab.min.trim().toDoubleOrNull()
        val max = lab.max.trim().toDoubleOrNull()
        return when {
            min != null && value < min -> BELOW
            max != null && value > max -> ABOVE
            else -> ""
        }
    }

    /** The newest [limit] measurements, oldest first, which is how the legacy chart draws them. */
    fun growthSeries(entries: List<GrowthEntry>, limit: Int = 8): List<GrowthEntry> =
        entries.take(limit).reversed()

    /** The WHO row closest to the child's age in months (Family.jsx:305). Ties keep the earlier row. */
    fun whoRef(months: Int, rows: List<WhoRow> = FamilyWho.ROWS): WhoRow? =
        rows.minByOrNull { Math.abs(it.m - months) }
}
