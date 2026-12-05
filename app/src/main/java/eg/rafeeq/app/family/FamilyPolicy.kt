package eg.rafeeq.app.family

import java.time.Instant

/**
 * utils/entitlements.js, the family slice. The plan limits the reminder schedule is filtered through;
 * vault document limits live in core/Entitlements.
 */
object FamilyPolicy {
    data class Policy(
        val schemaVersion: Int = 1,
        val freeChildren: Int = 1,
        val proMembers: Int = 12,
        val freeReminders: Int = 2,
        val proReminders: Int = 30,
        val reminderGraceDays: Int = 7,
        val proNoticeLeadDays: Int = 7,
        val proNoticeFinalDays: Int = 1
    )

    val DEFAULTS = Policy()

    private val bounds: Map<String, IntRange> = mapOf(
        "freeChildren" to 1..3, "proMembers" to 4..20, "freeReminders" to 2..5,
        "proReminders" to 6..100, "reminderGraceDays" to 1..30,
        "proNoticeLeadDays" to 0..30, "proNoticeFinalDays" to 0..14
    )

    /** A policy is only trusted when it says schemaVersion 1; each value must sit inside its bounds. */
    fun policyOf(values: Map<String, Any?>?): Policy {
        if (values?.get("schemaVersion") != 1 && (values?.get("schemaVersion") as? Number)?.toInt() != 1) return DEFAULTS
        fun read(key: String, fallback: Int): Int {
            val number = (values[key] as? Number)?.toInt() ?: return fallback
            val range = bounds[key] ?: return fallback
            return if (number in range) number else fallback
        }
        return Policy(
            freeChildren = read("freeChildren", DEFAULTS.freeChildren),
            proMembers = read("proMembers", DEFAULTS.proMembers),
            freeReminders = read("freeReminders", DEFAULTS.freeReminders),
            proReminders = read("proReminders", DEFAULTS.proReminders),
            reminderGraceDays = read("reminderGraceDays", DEFAULTS.reminderGraceDays),
            proNoticeLeadDays = read("proNoticeLeadDays", DEFAULTS.proNoticeLeadDays),
            proNoticeFinalDays = read("proNoticeFinalDays", DEFAULTS.proNoticeFinalDays)
        )
    }

    fun isPersonalMember(member: FamilyMember?): Boolean =
        member != null && (member.id == "self" || member.relation == "شخصي")

    fun isChildMember(member: FamilyMember?): Boolean =
        member != null && !isPersonalMember(member) &&
            (member.role == "child" || listOf("طفل", "طفلة", "ابن", "ابنة").contains(member.relation))

    fun selectionWithinLimit(records: List<FamilyMember>, selected: List<String>, limit: Int): List<String> {
        val ids = records.map { it.id }.toSet()
        val chosen = selected.distinct().filter { ids.contains(it) }.take(limit)
        return if (records.size <= limit) records.map { it.id } else chosen
    }

    /**
     * Retained paid schedules are capped by known expiry even if the app is closed or offline. Free
     * members keep their own reminders; everything else needs pro (or the medication grace window).
     */
    fun reminderEntitlements(
        items: List<ReminderItem>,
        members: List<FamilyMember>,
        meds: List<FamilyMed>,
        selected: List<String>,
        pro: Boolean,
        expiresAt: String?,
        graceEndsAt: Long,
        policy: Policy,
        now: Instant
    ): List<ReminderItem> {
        val free = (members.filter { isPersonalMember(it) }.map { it.id } +
            selectionWithinLimit(members.filter { isChildMember(it) }, selected, policy.freeChildren)).toSet()
        val medicationIds = meds
            .filter { !it.stopped && (it.ongoing || it.taken < it.total) }
            .filter { free.contains(it.memberId) }
            .reversed()
            .take(policy.freeReminders)
            .map { it.id }
            .toSet()
        val expiry = parseInstant(expiresAt)
        val cutoff = expiry?.toEpochMilli()?.plus(policy.reminderGraceDays * 86_400_000L) ?: graceEndsAt
        return items.filter { item ->
            if (free.contains(item.memberId) && (item.medId == null || medicationIds.contains(item.medId))) return@filter true
            val end = if (item.medId != null) cutoff else (expiry?.toEpochMilli() ?: 0L)
            (pro || item.medId != null) && item.at.toEpochMilli() < end && item.at.toEpochMilli() > now.toEpochMilli()
        }
    }

    fun parseInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { Instant.parse(value) }.getOrNull()
    }
}
