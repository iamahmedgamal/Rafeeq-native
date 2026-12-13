package eg.rafeeq.app.notif

import eg.rafeeq.app.profile.QuietHours

/**
 * The pure half of the scheduling in utils/notificationPrefs.js: quiet hours, the advice cap and the
 * advice plan (ids 9300+, channel choice). Device scheduling is separate.
 */
object NotifPlan {
    private fun hhmm(v: String?): Pair<Int, Int>? {
        val s = v ?: return null
        val parts = s.split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h to m
    }

    /** isWithinQuietHours: a window that wraps midnight is inside when the time is after the start or before the end. */
    fun quietContains(hour: Int, minute: Int, qh: QuietHours?): Boolean {
        if (qh?.enabled != true) return false
        val (fh, fm) = hhmm(qh.from ?: "23:00") ?: return false
        val (th, tm) = hhmm(qh.to ?: "07:00") ?: return false
        val cur = hour.coerceAtLeast(0) * 60 + minute.coerceAtLeast(0)
        val start = fh * 60 + fm
        val end = th * 60 + tm
        if (start == end) return false
        return if (start < end) cur >= start && cur < end else cur >= start || cur < end
    }

    data class PlannedAdvice(val id: Int, val template: String, val silent: Boolean)

    /**
     * scheduleSmartNotifications' plan: disabled policy gives nothing, templates are cut to the first 35, the
     * category has to be on, the cap applies per weekday, and anything landing inside quiet hours is dropped.
     * A template hour of 0 falls back to 8, as `Number(tpl.hour)||8` does.
     */
    fun advicePlan(list: List<AdviceTemplate>, smart: Map<String, String>, policyEnabled: Boolean, max: Int, quiet: QuietHours?): List<PlannedAdvice> {
        if (!policyEnabled) return emptyList()
        val eligible = list.take(35).filter { it.enabled && (smart[it.cat] ?: "off") != "off" }
        val out = mutableListOf<PlannedAdvice>()
        AdviceTemplates.pick(eligible, max).forEachIndexed { idx, tpl ->
            val mode = smart[tpl.cat] ?: "off"
            if (mode == "off") return@forEachIndexed
            val hour = if (tpl.hour == 0) 8 else tpl.hour.coerceIn(0, 23)
            val minute = tpl.minute.coerceIn(0, 59)
            if (quietContains(hour, minute, quiet)) return@forEachIndexed
            out += PlannedAdvice(9300 + idx, tpl.id, mode == "silent")
        }
        return out
    }
}
