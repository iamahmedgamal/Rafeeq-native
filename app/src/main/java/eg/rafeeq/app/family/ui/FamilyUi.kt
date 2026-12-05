package eg.rafeeq.app.family.ui

import eg.rafeeq.app.family.DoseEntry
import eg.rafeeq.app.family.FamilyDates
import eg.rafeeq.app.family.FamilyDoseLog
import eg.rafeeq.app.family.FamilyFever
import eg.rafeeq.app.family.FamilyRecords
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.LabEntry
import eg.rafeeq.app.family.WhoRow
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyPolicy
import eg.rafeeq.app.family.FamilySafety
import eg.rafeeq.app.family.VitalReading
import eg.rafeeq.app.family.InfantEntry
import eg.rafeeq.app.family.InfantLog
import eg.rafeeq.app.family.MedicalCard
import eg.rafeeq.app.family.Vitals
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

/**
 * The sections that are actually built. A section that is not built is not offered at all: a tab that
 * opens onto a placeholder is worse than a tab that is not there, so this set is the whole gate.
 */
val BUILT_TABS: Set<FamilyTab> = setOf(
    FamilyTab.VACCINES, FamilyTab.MEDS, FamilyTab.FEVER, FamilyTab.GROWTH, FamilyTab.LABS,
    FamilyTab.QA, FamilyTab.FIRSTAID, FamilyTab.VITALS, FamilyTab.EMERGENCY
)

/** Tabs a member may see: only built sections, and an adult has no vaccination tab (Family.jsx:179). */
fun tabsFor(member: FamilyMember?): List<FamilyTab> =
    FamilyTab.entries.filter { BUILT_TABS.contains(it) && !(it == FamilyTab.VACCINES && FamilyLogic.isAdultMember(member)) }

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
    val meds: List<FamilyMed> = emptyList(),
    val fevers: List<FeverEntry> = emptyList(),
    val growth: List<GrowthEntry> = emptyList(),
    val labs: List<LabEntry> = emptyList(),
    val doses: List<DoseEntry> = emptyList(),
    val vitals: List<VitalReading> = emptyList(),
    val infantLogs: List<InfantEntry> = emptyList()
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

    /** Whether one member may be edited: their own record, pro, or a child inside the free selection. */
    fun canEditMember(id: String): Boolean {
        val member = members.firstOrNull { it.id == id } ?: return false
        return FamilyPolicy.isPersonalMember(member) || pro || activeFree.contains(id)
    }

    /**
     * Family.jsx:228. The name, relation and birth date change; the id, the vaccines and everything recorded
     * against the member stay. A personal member keeps its own relation, a blank birth date keeps the old one,
     * and "شخص بالغ" or "أخرى" take the free-text relation when one was typed.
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
     * The last member cannot be deleted. Infant logs and the local dose log go too: legacy had neither, and
     * leaving them behind would keep records no screen can reach again.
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
            vitals = vitals.filterNot { it.memberId == id },
            infantLogs = infantLogs.filterNot { it.childId == id },
            doses = doses.filterNot { it.memberId == id },
            freeChildren = freeChildren - id
        ).retab()
    }

    /** Family.jsx:550: a supplement can be paused and resumed; a timed course cannot. */
    fun toggleStopped(id: String): FamilyUi {
        if (!editable) return this
        return copy(meds = meds.map { if (it.id == id && it.ongoing) it.copy(stopped = !it.stopped) else it })
    }

    /** "صفتك في الأسرة" (Family.jsx:384). Anything outside the five stays as it was. */
    fun setSelfRole(role: String): FamilyUi =
        if (FamilyLogic.SELF_ROLES.contains(role)) copy(selfRole = role) else this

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

    /** A dose the age already passed and that is still unticked. */
    data class PastDose(val stage: VaccineStage, val id: String, val name: String)

    /** Doses the age already passed and that are still unticked, as the confirm list shows them. */
    fun pastItems(today: LocalDate, stages: List<VaccineStage> = FamilyVaccines.STAGES): List<PastDose> {
        val months = FamilyLogic.calcAge(active.birthDate, today).months
        return stages.filter { it.months <= months }.flatMap { stage ->
            stage.mandatory.filter { !it.supplement && !active.vaccines.contains(it.id) }
                .map { PastDose(stage, it.id, it.name) }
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

    val memberFevers: List<FeverEntry> get() = fevers.filter { it.memberId == active.id }

    /** A new reading is prepended, exactly as legacy does, and refused for a read-only member. */
    fun addFever(temp: String, note: String, remindHours: Int, now: Instant, id: String): FamilyUi {
        if (!editable || temp.isBlank()) return this
        val entry = FamilyFever.addFever(active.id, temp, note, remindHours, now, id)
        return copy(fevers = listOf(entry) + fevers)
    }

    fun registerDose(medId: String, now: Instant): FamilyUi {
        if (!editable) return this
        return copy(meds = meds.map { if (it.id == medId) FamilyFever.registerDose(it, now) else it })
    }

    /** Family.jsx:606: a single fever reading can be deleted from the timeline. */
    fun removeFever(id: String): FamilyUi =
        if (!editable) this else copy(fevers = fevers.filterNot { it.id == id })

    /** The unified fever and dose timeline for the active member. */
    fun timeline(limit: Int = 25) =
        FamilyFever.timeline(memberFevers, meds.filter { it.memberId == active.id }, limit)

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

    val memberDoses: List<DoseEntry> get() = FamilyDoseLog.forMember(doses, active.id)

    /** The duplicate question for one medicine, from this device's log. */
    fun doseDuplicate(med: FamilyMed, now: Instant): FamilySafety.DuplicateCheck =
        FamilyDoseLog.duplicate(doses, active.id, med, now)

    /** Records a dose on this device. Refused for a read-only member, like every other write on this screen. */
    fun recordDose(med: FamilyMed, dose: String, note: String, now: Instant, id: String): FamilyUi {
        if (!editable) return this
        val entry = FamilyDoseLog.add(doses, active.id, med, dose, note, now, id) ?: return this
        return copy(doses = listOf(entry) + doses)
    }

    /** This child's quick log, newest first. */
    val activeInfantLogs: List<InfantEntry> get() = InfantLog.forChild(infantLogs, active.id)

    fun infantCounts(now: Long): InfantLog.DayCounts = InfantLog.counts(infantLogs, active.id, now)

    fun addInfant(type: String, detail: String, now: Long, id: String): FamilyUi {
        if (!editable) return this
        return copy(infantLogs = InfantLog.add(infantLogs, InfantEntry(id, active.id, type, detail, now)))
    }

    fun removeInfant(id: String): FamilyUi =
        if (!editable) this else copy(infantLogs = infantLogs.filterNot { it.id == id })

    /** The emergency card lives on the member, exactly as EmergencyCard.jsx stores it. */
    fun setMedicalCard(card: Map<String, String>): FamilyUi {
        if (!editable) return this
        val member = active
        val updated = member.copy(medicalCard = MedicalCard.normalize(card))
        return copy(members = members.map { if (it.id == member.id) updated else it })
    }

    /** This member's readings, newest first, optionally of one type. */
    fun memberVitals(type: String? = null): List<VitalReading> = Vitals.readingsFor(vitals, active.id, type)

    /** The newest reading of each type, which is what the type cards show. */
    fun latestVital(type: String): VitalReading? = memberVitals(type).firstOrNull()

    /** Records a reading. Null when a value is missing or out of range, which is what the form reports. */
    fun addVital(type: String, raw: Map<String, String?>, now: Instant, id: String): FamilyUi? {
        if (!editable) return null
        val next = Vitals.addReading(vitals, raw + ("at" to now.toEpochMilli().toString()), type, active.id, id, now.toEpochMilli())
            ?: return null
        return copy(vitals = next)
    }

    fun removeVital(id: String): FamilyUi =
        if (!editable) this else copy(vitals = vitals.filterNot { it.id == id })

    fun clearFevers(): FamilyUi =
        if (!editable) this else copy(fevers = fevers.filterNot { it.memberId == active.id })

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
            val repaired = ui.copy(selId = if (list.any { it.id == ui.selId }) ui.selId else list.first().id).retab()
            // A stored tab that is not built falls back to the member's first offered section.
            return if (tabsFor(repaired.active).contains(repaired.tab)) repaired
            else repaired.copy(tab = tabsFor(repaired.active).first())
        }
    }
}
