package eg.rafeeq.app.family.ui

import eg.rafeeq.app.family.FamilyDates
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilyVaccines
import eg.rafeeq.app.family.VaccineStage
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The nine sections of the family screen (Family.jsx:403 SectionSwitch). */
enum class FamilyTab(val id: String, val label: String) {
    VACCINES("vaccines", "التطعيمات"),
    MEDS("meds", "الأدوية والجرعات"),
    VITALS("vitals", "قراءاتي"),
    EMERGENCY("emergency", "طوارئ"),
    FEVER("fever", "سجل الحرارة"),
    GROWTH("growth", "النمو"),
    LABS("labs", "التحاليل"),
    QA("qa", "أسئلة تربوية"),
    FIRSTAID("firstaid", "إسعافات وطوارئ");

    companion object {
        fun of(id: String?): FamilyTab = entries.firstOrNull { it.id == id } ?: VACCINES
    }
}

/** Tabs a member may see: an adult has no vaccination tab (Family.jsx:179 and the SectionSwitch filter). */
fun tabsFor(member: FamilyMember?): List<FamilyTab> =
    if (FamilyLogic.isAdultMember(member)) FamilyTab.entries.filter { it != FamilyTab.VACCINES } else FamilyTab.entries.toList()

/** Tabs that stay editable for a read-only member (Family.jsx:405 fieldset). */
val ALWAYS_EDITABLE = setOf(FamilyTab.QA, FamilyTab.FIRSTAID, FamilyTab.EMERGENCY, FamilyTab.VITALS)

/**
 * The family screen's state, with no Compose in it. The rules here are the ones Family.jsx applies:
 * the self member always exists, an adult member never lands on the vaccination tab, a child outside
 * the free selection is read-only, and a vaccine tick records the date it was ticked.
 */
data class FamilyUi(
    val members: List<FamilyMember> = listOf(SELF),
    val selId: String = SELF.id,
    val tab: FamilyTab = FamilyTab.VACCINES,
    val selfRole: String = "شخصي",
    val freeChildren: List<String> = emptyList(),
    val showNames: Boolean = true,
    val remindersOn: Boolean = true,
    val pro: Boolean = false,
    val meds: List<FamilyMed> = emptyList()
) {
    val active: FamilyMember get() = members.firstOrNull { it.id == selId } ?: members.first()
    val children: List<FamilyMember> get() = members.filter { FamilyPolicy.isChildMember(it) }
    val activeFree: List<String> get() = FamilyPolicy.selectionWithinLimit(children, freeChildren, FamilyPolicy.DEFAULTS.freeChildren)
    val canEdit: Boolean get() = FamilyPolicy.isPersonalMember(active) || pro || activeFree.contains(active.id)
    val locked: Boolean get() = !canEdit
    val editable: Boolean get() = !locked || ALWAYS_EDITABLE.contains(tab)

    fun select(id: String): FamilyUi = copy(selId = id).retab()

    /** Legacy effect: choosing an adult while on the vaccination tab moves to medication. */
    fun retab(): FamilyUi =
        if (FamilyLogic.isAdultMember(active) && tab == FamilyTab.VACCINES) copy(tab = FamilyTab.MEDS) else this

    fun selectTab(next: FamilyTab): FamilyUi =
        if (tabsFor(active).contains(next)) copy(tab = next) else this

    /** The free-child selection the plan allows (Family.jsx chooseFree). */
    fun chooseFree(id: String): FamilyUi {
        val limit = FamilyPolicy.DEFAULTS.freeChildren
        val next = if (limit == 1) listOf(id) else (freeChildren.filter { it != id } + id).takeLast(limit)
        return copy(freeChildren = next)
    }

    /** A tick records the date; an untick leaves the recorded date alone, exactly as legacy does. */
    fun toggleVaccine(vaccineId: String, today: LocalDate): FamilyUi {
        if (!editable) return this
        val member = active
        val has = member.vaccines.contains(vaccineId)
        val nextVaccines = if (has) member.vaccines - vaccineId else member.vaccines + vaccineId
        val meta = member.vacMeta.toMutableMap()
        if (!has && meta[vaccineId]?.get("date").isNullOrBlank()) {
            meta[vaccineId] = (meta[vaccineId] ?: emptyMap()) + ("date" to today.toString())
        }
        val updated = member.copy(vaccines = nextVaccines, vacMeta = meta)
        return copy(members = members.map { if (it.id == member.id) updated else it })
    }

    fun updateVacMeta(vaccineId: String, field: String, value: String): FamilyUi {
        if (!editable) return this
        val member = active
        val meta = member.vacMeta.toMutableMap()
        meta[vaccineId] = (meta[vaccineId] ?: emptyMap()) + (field to value)
        val updated = member.copy(vacMeta = meta)
        return copy(members = members.map { if (it.id == member.id) updated else it })
    }

    /** Mandatory, non-supplement doses: how many are recorded and how many the age already passed. */
    fun vaccineProgress(stages: List<VaccineStage> = FamilyVaccines.STAGES): Pair<Int, Int> {
        val all = stages.flatMap { it.mandatory }.filter { !it.supplement }
        val done = all.count { active.vaccines.contains(it.id) }
        return done to all.size
    }

    /** Doses the age already passed and that are still unticked, as the confirm list shows them. */
    fun pastItems(today: LocalDate, stages: List<VaccineStage> = FamilyVaccines.STAGES): List<Pair<VaccineStage, String>> {
        val months = FamilyLogic.calcAge(active.birthDate, today).months
        return stages.filter { it.months <= months }.flatMap { stage ->
            stage.mandatory.filter { !it.supplement && !active.vaccines.contains(it.id) }.map { stage to it.name }
        }
    }

    /** Doses still owed for the member's age; an adult owes none. */
    fun dueVaccines(today: LocalDate, stages: List<VaccineStage> = FamilyVaccines.STAGES): Int {
        if (FamilyLogic.isAdultMember(active)) return 0
        val months = FamilyLogic.calcAge(active.birthDate, today).months
        return stages.count { stage ->
            stage.months <= months && stage.mandatory.any { !it.supplement && !active.vaccines.contains(it.id) }
        }
    }

    fun nextStage(now: Instant, zone: ZoneId = ZoneId.systemDefault(), stages: List<VaccineStage> = FamilyVaccines.STAGES) =
        FamilyDates.nextVaccineStage(
            stages = stages,
            birthDate = active.birthDate,
            isIncomplete = { stage -> stage.mandatory.any { !it.supplement && !active.vaccines.contains(it.id) } },
            now = now,
            zone = zone
        )

    /** Autocomplete lists built only from what the user already entered. */
    val knownDoctors: List<String> get() = meds.map { it.doctor }.filter { it.isNotBlank() }.distinct()
    val knownLabs: List<String> get() = emptyList()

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
            return ui.copy(selId = if (list.any { it.id == ui.selId }) ui.selId else list.first().id).retab()
        }
    }
}
