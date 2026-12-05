package eg.rafeeq.app.family

import java.time.Instant

/**
 * utils/familyReminders.js proExpiryReminders and hasAffectedSchedules. One notice before expiry, and
 * only for people whose schedules expiry would actually affect; a final-day notice is opt-in. Nothing
 * is sent after expiry.
 *
 * The body is a deliberate departure from legacy (ruled 2026-12-05). Legacy told the reader to review
 * "جدول تذكيرات الأدوية", a reminders schedule this build cannot produce: there is no scheduling seam. The
 * sentence now names the export that does exist, in legacy's own words for that action. Do not put a schedule
 * back into this string when the paid-period banner is built, unless the seam is built with it.
 */
object FamilyPro {

    data class Notice(val key: String, val at: Instant, val title: String, val body: String, val targetTab: String)

    fun expiryReminders(
        expiresAt: String?,
        policy: FamilyPolicy.Policy,
        affected: Boolean,
        optIn: Boolean,
        healthFeatures: Boolean = true
    ): List<Notice> {
        val end = FamilyPolicy.parseInstant(expiresAt) ?: return emptyList()
        val first = policy.proNoticeLeadDays
        val final = policy.proNoticeFinalDays
        val rows = mutableListOf<Pair<Int, String>>()
        if (healthFeatures && affected && first > 0) {
            rows += first to "اشتراك رفيق برو هينتهي بعد $first يوم. صدّر جدول الجرعات من «الأدوية والجرعات» وراجع بديل قبل الموعد."
        }
        if (optIn && final > 0) {
            val body = if (healthFeatures) "اشتراك رفيق برو هينتهي بعد $final يوم. صدّر جدول الجرعات من «الأدوية والجرعات» وراجع بديل قبل الموعد."
            else "اشتراكك هينتهي بعد $final يوم. راجع خيارات التجديد من حسابك."
            rows += final to body
        }
        return rows.sortedByDescending { it.first }.map { (days, body) ->
            Notice(
                key = "pro:${end.toEpochMilli()}:-$days",
                at = end.minusSeconds(days.toLong() * 86_400L),
                title = if (healthFeatures) "اشتراك رفيق برو" else "انتهاء الاشتراك",
                body = body,
                targetTab = "profile"
            )
        }
    }

    /** True when the person has schedules or members beyond the free limits, so expiry would affect them. */
    fun hasAffectedSchedules(
        members: List<FamilyMember>,
        meds: List<FamilyMed>,
        policy: FamilyPolicy.Policy,
        healthFeatures: Boolean = true
    ): Boolean {
        if (!healthFeatures) return false
        val others = members.filter { !FamilyPolicy.isPersonalMember(it) }
        val children = others.filter { FamilyPolicy.isChildMember(it) }
        if (others.size > children.size || children.size > policy.freeChildren) return true
        val active = meds.filter { !it.stopped && (it.ongoing || it.taken < it.total) }
        return active.size > policy.freeReminders
    }
}
