package eg.rafeeq.app.family

import java.time.Instant

/** A household role (utils/familySafety.js FAMILY_ROLES). */
data class FamilyRole(val id: String, val label: String, val canAdmin: Boolean, val canLogMed: Boolean)

/**
 * The household safety rules from utils/familySafety.js (2.10.53): who may manage the family, whether an
 * invite is still usable, and the duplicate-dose check.
 *
 * The duplicate check is the part that matters outside the sharing feature: "did this child already get this
 * medicine a few minutes ago" has to answer the same way whether the log came from another phone or from this
 * one, so it is a pure function over the log and is tested against the legacy source.
 */
object FamilySafety {

    const val USED_OR_REVOKED = "الدعوة مستخدمة أو ملغاة"
    const val EXPIRED = "انتهت صلاحية كود الدعوة"

    /** Legacy order, because the role picker shows them in this order. */
    val ROLES: Map<String, FamilyRole> = linkedMapOf(
        "husband" to FamilyRole("husband", "الزوج", canAdmin = true, canLogMed = true),
        "wife" to FamilyRole("wife", "الزوجة", canAdmin = true, canLogMed = true),
        "parent" to FamilyRole("parent", "ولي أمر", canAdmin = true, canLogMed = true),
        "caregiver" to FamilyRole("caregiver", "مرافق / جليسة (صلاحية محدودة)", canAdmin = false, canLogMed = true)
    )

    fun canManageFamily(role: String?): Boolean = ROLES[role]?.canAdmin == true

    data class Invite(val used: Boolean = false, val revoked: Boolean = false, val expiresAt: String? = null)

    data class InviteCheck(val ok: Boolean, val reason: String?)

    fun isInviteValid(invite: Invite?, nowMs: Long): InviteCheck {
        if (invite == null || invite.used || invite.revoked) return InviteCheck(false, USED_OR_REVOKED)
        val expires = invite.expiresAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
        if (expires == null || expires <= nowMs) return InviteCheck(false, EXPIRED)
        return InviteCheck(true, null)
    }

    /** One recorded dose. The legacy log entry carries more, but these three fields decide the duplicate. */
    data class DoseLog(val id: String, val childId: String, val medId: String, val administeredAt: String)

    data class DuplicateCheck(val duplicate: Boolean, val lastLog: DoseLog?, val minutesAgo: Long?)

    /**
     * The most recent dose for this child and medicine, and whether it falls inside [minIntervalMinutes].
     * A dose recorded in the future gives a negative age and is not a duplicate, exactly as legacy behaves.
     */
    fun checkDuplicateAdministration(
        logs: List<DoseLog>,
        childId: String,
        medId: String,
        minIntervalMinutes: Int = 120,
        nowMs: Long
    ): DuplicateCheck {
        val recent = logs
            .filter { it.childId == childId && it.medId == medId && it.administeredAt.isNotBlank() }
            .sortedByDescending { runCatching { Instant.parse(it.administeredAt).toEpochMilli() }.getOrDefault(Long.MIN_VALUE) }
            .firstOrNull()
            ?: return DuplicateCheck(false, null, null)
        val minutes = Math.floorDiv(nowMs - Instant.parse(recent.administeredAt).toEpochMilli(), 60_000L)
        return DuplicateCheck(minutes >= 0 && minutes < minIntervalMinutes.toLong(), recent, minutes)
    }
}
