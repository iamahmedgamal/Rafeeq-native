package eg.rafeeq.app.family

import java.time.Instant

/** A household role (utils/familySafety.js FAMILY_ROLES). */
data class FamilyRole(val id: String, val label: String, val canAdmin: Boolean, val canLogMed: Boolean)

/**
 * The household safety rules from utils/familySafety.js (2.10.53): who may manage the family and whether an
 * invite is still usable. The duplicate-dose check that used to live here went with the medication section
 * on 12 Dec 2026.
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
}
