package eg.rafeeq.app.notif

/** A scheduled advice template: which advice category it belongs to and the weekday it fires (0 or 7-9 = every day, as in the legacy data). */
data class AdviceTemplate(val id: String, val cat: String, val weekday: Int, val hour: Int = 8, val minute: Int = 0, val enabled: Boolean = true)

/** Port of utils/notificationPrefs.js pickAdviceTemplates: keep a template only when it stays inside the daily cap on every day it fires. */
object AdviceTemplates {
    val PRIORITY = mapOf("smartAdhkar" to 1, "smartFasting" to 2, "smartServices" to 3, "smartFamily" to 4, "smartGeneral" to 5)

    fun pick(list: List<AdviceTemplate>, max: Int): List<AdviceTemplate> {
        class Row(val idx: Int, val pr: Int, val days: List<Int>)
        val rows = list.mapIndexed { idx, tpl ->
            Row(idx, PRIORITY[tpl.cat] ?: 5, if (tpl.weekday in 1..7) listOf(tpl.weekday) else (1..7).toList())
        }
        val keep = mutableSetOf<Int>()
        for (r in rows) {
            val ok = r.days.all { d ->
                val day = rows.filter { d in it.days }.sortedWith(compareBy({ it.pr }, { it.idx }))
                day.indexOfFirst { it.idx == r.idx } < max
            }
            if (ok) keep.add(r.idx)
        }
        return list.filterIndexed { i, _ -> i in keep }
    }
}
