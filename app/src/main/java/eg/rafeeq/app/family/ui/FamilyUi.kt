package eg.rafeeq.app.family.ui

import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy

/**
 * The household screen's state, with no Compose in it. The rules here are the ones Family.jsx applies:
 * the self member always exists, and a child outside the free selection is read-only.
 *
 * The screen is the household and nothing else now. The medical sections and the growth records left on
 * 12 Dec 2026, and the parenting questions followed them the same day: a record no screen can reach is not
 * kept here as state, and neither is a section.
 */
data class FamilyUi(
    val members: List<FamilyMember> = listOf(SELF),
    val selId: String = SELF.id,
    val selfRole: String = "شخصي",
    val freeChildren: List<String> = emptyList(),
    val showNames: Boolean = true,
    val remindersOn: Boolean = true,
    val pro: Boolean = false
) {
    val active: FamilyMember get() = members.firstOrNull { it.id == selId } ?: members.first()
    val children: List<FamilyMember> get() = members.filter { FamilyPolicy.isChildMember(it) }
    val activeFree: List<String> get() = FamilyPolicy.selectionWithinLimit(children, freeChildren, FamilyPolicy.DEFAULTS.freeChildren)
    val canEdit: Boolean get() = FamilyPolicy.isPersonalMember(active) || pro || activeFree.contains(active.id)
    val locked: Boolean get() = !canEdit
    val editable: Boolean get() = !locked

    fun select(id: String): FamilyUi = copy(selId = id)

    /** The free-child selection the plan allows (Family.jsx chooseFree). */
    fun chooseFree(id: String): FamilyUi {
        val limit = FamilyPolicy.DEFAULTS.freeChildren
        val next = if (limit == 1) listOf(id) else (freeChildren.filter { it != id } + id).takeLast(limit)
        return copy(freeChildren = next)
    }

    /** Whether one member may be edited: their own record, pro, or a child inside the free selection. */
    fun canEditMember(id: String): Boolean {
        val member = members.firstOrNull { it.id == id } ?: return false
        return FamilyPolicy.isPersonalMember(member) || pro || activeFree.contains(id)
    }

    /**
     * Family.jsx:228. The name, relation and birth date change; the id and everything recorded against the
     * member stay. A personal member keeps its own relation, a blank birth date keeps the old one, and
     * "شخص بالغ" or "أخرى" take the free-text relation when one was typed.
     */
    fun updateMember(id: String, name: String, relation: String, customRelation: String, birthDate: String): FamilyUi {
        val target = members.firstOrNull { it.id == id } ?: return this
        if (!canEditMember(id)) return this
        if (!pro && !FamilyPolicy.isPersonalMember(target) && !FamilyLogic.isChildRelation(relation)) return this
        val nextRelation = when {
            FamilyPolicy.isPersonalMember(target) -> target.relation
            FamilyLogic.takesCustomRelation(relation) && customRelation.isNotBlank() -> customRelation.trim()
            else -> relation
        }
        return copy(members = members.map {
            if (it.id != id) it
            else it.copy(
                name = name.trim().ifBlank { it.name },
                relation = nextRelation,
                birthDate = birthDate.ifBlank { it.birthDate }
            )
        })
    }

    /**
     * Family.jsx:322. Deleting a member takes every record filed against them and selects whoever is left.
     * The last member cannot be deleted.
     */
    fun removeMember(id: String): FamilyUi {
        if (members.size < 2) return this
        val rest = members.filter { it.id != id }
        if (rest.size == members.size) return this
        return copy(
            members = rest,
            selId = if (selId == id) rest.first().id else selId,
            freeChildren = freeChildren - id
        )
    }

    /** "صفتك في الأسرة" (Family.jsx:384). Anything outside the five stays as it was. */
    fun setSelfRole(role: String): FamilyUi =
        if (FamilyLogic.SELF_ROLES.contains(role)) copy(selfRole = role) else this

    companion object {
        val SELF = FamilyMember(id = "self", name = "أنا", relation = "شخصي")

        /** Legacy members bootstrap: the self member is always present and always first. */
        fun ensureSelf(members: List<FamilyMember>): List<FamilyMember> {
            val hasSelf = members.any { it.id == "self" || it.relation == "شخصي" }
            return if (hasSelf) members else listOf(SELF) + members
        }

        fun fromStored(members: List<FamilyMember>, selId: String?): FamilyUi {
            val list = ensureSelf(members.ifEmpty { listOf(SELF) })
            val ui = FamilyUi(members = list, selId = selId ?: list.first().id)
            return ui.copy(selId = if (list.any { it.id == ui.selId }) ui.selId else list.first().id)
        }
    }
}
