package eg.rafeeq.app.ui.home

internal object HomeLayoutRules {
    fun todayAmount(data: Map<String, String>): Double? =
        data["expTodayNum"]?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }

    fun badge(count: Int) = if (count > 99) "\u200E99+" else count.toString()

    // Keep the usual three columns unless the labels need more room.
    fun columns(widthDp: Int, fontScale: Float): Int {
        val room = (widthDp - 32).coerceAtLeast(1)
        val scale = fontScale.coerceAtLeast(1f)
        return when {
            room < 136f * scale -> 1
            room < 220f * scale -> 2
            else -> 3
        }
    }

    fun tap(ids: List<String>, selected: String?, target: String): Pair<String?, List<String>?> {
        if (target !in ids || selected == target) return null to null
        if (selected == null || selected !in ids) return target to null
        return null to OrderEditor.drop(ids, selected, ids.indexOf(target))
    }
}
