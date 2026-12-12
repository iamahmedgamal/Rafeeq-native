package eg.rafeeq.app.family

/** Family.jsx:276-286 (growth and labs) and the printed-range flag on a lab row. */
object FamilyRecords {

    const val BELOW = "أقل من المرجع"
    const val ABOVE = "أعلى من المرجع"

    /** A measurement needs a weight or a height; both blank records nothing. */
    /** The newest [limit] measurements, oldest first, which is how the legacy chart draws them. */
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
    /** The WHO row closest to the child's age in months (Family.jsx:305). Ties keep the earlier row. */
        rows.minByOrNull { Math.abs(it.m - months) }
}
