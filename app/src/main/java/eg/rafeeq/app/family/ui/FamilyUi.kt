package eg.rafeeq.app.family.ui

import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.LabEntry
import eg.rafeeq.app.family.WhoRow
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy
import java.time.LocalDate

/** The sections of the family screen that are built. */
enum class FamilyTab(val id: String, val label: String) {
    GROWTH("growth", "النمو"),
    QA("qa", "أسئلة تربوية");

    companion object {
        fun of(id: String?): FamilyTab = entries.firstOrNull { it.id == id } ?: GROWTH
    }
}

/**
 * The sections that are actually built. A section that is not built is not offered at all: a tab that
 * opens onto a placeholder is worse than a tab that is not there, so this set is the whole gate.
 */
val BUILT_TABS: Set<FamilyTab> = setOf(FamilyTab.GROWTH, FamilyTab.QA)

/** Tabs a member may see. */
fun tabsFor(): List<FamilyTab> = FamilyTab.entries.filter { BUILT_TABS.contains(it) }

/** Tabs that stay editable for a read-only member (Family.jsx:405 fieldset). */
val ALWAYS_EDITABLE = setOf(FamilyTab.QA)

/**
 * The family screen's state, with no Compose in it. The rules here are the ones Family.jsx applies:
 * the self member always exists, and a child outside the free selection is read-only.
 *
 * The medical sections left the screen (12 Dec 2026), and with them the readings, doses, infant log and
 * emergency card they held: a record no screen can reach is not kept here as state. What the screen no
 * longer offers to record is not read back either, so the stored lists below are the ones the screen
 * still shows and writes.
 */
data class FamilyUi(
    val members: List<FamilyMember> = listOf(SELF),
    val selId: String = SELF.id,
    val tab: FamilyTab = FamilyTab.GROWTH,
    val selfRole: String = "شخصي",
    val freeChildren: List<String> = emptyList(),
    val showNames: Boolean = true,
    val remindersOn: Boolean = true,
    val pro: Boolean = false,
    val meds: List<FamilyMed> = emptyList(),
    val fevers: List<FeverEntry> = emptyList(),
    val growth: List<GrowthEntry> = emptyList(),
    val labs: List<LabEntry> = emptyList()
) {
    val active: FamilyMember get() = members.firstOrNull { it.id == selId } ?: members.first()
    val children: List<FamilyMember> get() = members.filter { FamilyPolicy.isChildMember(it) }
    val activeFree: List<String> get() = FamilyPolicy.selectionWithinLimit(children, freeChildren, FamilyPolicy.DEFAULTS.freeChildren)
    val canEdit: Boolean get() = FamilyPolicy.isPersonalMember(active) || pro || activeFree.contains(active.id)
    val locked: Boolean get() = !canEdit
    val editable: Boolean get() = !locked || ALWAYS_EDITABLE.contains(tab)

    fun select(id: String): FamilyUi = copy(selId = id)

    fun selectTab(next: FamilyTab): FamilyUi =
        if (tabsFor().contains(next)) copy(tab = next) else this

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
            meds = meds.filterNot { it.memberId == id },
            fevers = fevers.filterNot { it.memberId == id },
            growth = growth.filterNot { it.memberId == id },
            labs = labs.filterNot { it.memberId == id },
            freeChildren = freeChildren - id
        )
    }

    /** Family.jsx:550: a supplement can be paused and resumed; a timed course cannot. */
    fun toggleStopped(id: String): FamilyUi {
        if (!editable) return this
        return copy(meds = meds.map { if (it.id == id && it.ongoing) it.copy(stopped = !it.stopped) else it })
    }

    /** "صفتك في الأسرة" (Family.jsx:384). Anything outside the five stays as it was. */
    fun setSelfRole(role: String): FamilyUi =
        if (FamilyLogic.SELF_ROLES.contains(role)) copy(selfRole = role) else this

    val memberGrowth: List<GrowthEntry> get() = growth.filter { it.memberId == active.id }
    val memberLabs: List<LabEntry> get() = labs.filter { it.memberId == active.id }

    fun addGrowth(date: String, w: String, h: String, head: String, id: String): FamilyUi {
        if (!editable) return this
        val entry = FamilyRecords.addGrowth(active.id, date, w, h, head, id) ?: return this
        return copy(growth = listOf(entry) + growth)
    }

    fun addLab(name: String, value: String, min: String, max: String, date: String, center: String, note: String, photo: String, id: String): FamilyUi {
        if (!editable) return this
        val entry = FamilyRecords.addLab(active.id, name, value, min, max, date, center, note, photo, id) ?: return this
        return copy(labs = listOf(entry) + labs)
    }

    fun removeGrowth(id: String): FamilyUi =
        if (!editable) this else copy(growth = growth.filterNot { it.id == id })

    fun removeLab(id: String): FamilyUi =
        if (!editable) this else copy(labs = labs.filterNot { it.id == id })

    /** The WHO row the legacy screen shows beside the growth chart. */
    fun whoRef(today: LocalDate): WhoRow? =
        FamilyRecords.whoRef(FamilyLogic.calcAge(active.birthDate, today).months)

    /** Family.jsx:185: every lab center already recorded, across members, so the form can autocomplete it. */
    val knownLabs: List<String> get() = labs.map { it.center }.filter { it.isNotBlank() }.distinct()

    companion object {
        val SELF = FamilyMember(id = "self", name = "أنا", relation = "شخصي")

        /** Legacy members bootstrap: the self member is always present and always first. */
        fun ensureSelf(members: List<FamilyMember>): List<FamilyMember> {
            val hasSelf = members.any { it.id == "self" || it.relation == "شخصي" }
            return if (hasSelf) members else listOf(SELF) + members
        }

        fun fromStored(members: List<FamilyMember>, selId: String?, tabId: String?): FamilyUi {
            val list = ensureSelf(members.ifEmpty { listOf(SELF) })
            val ui = FamilyUi(members = list, selId = selId ?: list.first().id, tab = FamilyTab.of(tabId))
            val repaired = ui.copy(selId = if (list.any { it.id == ui.selId }) ui.selId else list.first().id)
            // A stored tab that is not built falls back to the member's first offered section.
            return if (tabsFor().contains(repaired.tab)) repaired
            else repaired.copy(tab = tabsFor().first())
        }
    }
}
