package eg.rafeeq.app.family

import java.time.Instant

/** One dose recorded on this device. Local only: nothing here knows about a member list, an invite or a server. */
data class DoseEntry(
    val id: String,
    val memberId: String,
    val medId: String,
    val medName: String,
    val dose: String,
    val note: String,
    val at: String
)

/**
 * The local dose log.
 *
 * Legacy logged doses into a shared Firestore collection inside the household block. This build has no network
 * and no accounts, so the record lives on the device and the duplicate warning runs against what is here. The
 * rule itself is not new: it is FamilySafety.checkDuplicateAdministration, ported from utils/familySafety.js and
 * tested against it.
 */
object FamilyDoseLog {

    /** Legacy (FamilyHousehold.jsx logDose): half the dosing interval, never less than an hour. */
    fun duplicateWindowMinutes(medHours: Int): Int = maxOf(60, Math.round(medHours * 60 * 0.5f))

    /** The entry a save would store, or null when there is nothing to store. */
    fun add(
        entries: List<DoseEntry>,
        memberId: String,
        med: FamilyMed,
        dose: String,
        note: String,
        now: Instant,
        id: String
    ): DoseEntry? {
        if (memberId.isBlank() || med.id.isBlank()) return null
        val given = dose.trim().ifBlank { med.dose.trim() }
        if (given.isBlank()) return null
        return DoseEntry(
            id = id,
            memberId = memberId,
            medId = med.id,
            medName = med.name,
            dose = given,
            note = note.trim(),
            at = now.toString()
        )
    }

    /** This member's doses, newest first. Parsed rather than compared as text: ISO timestamps vary in precision. */
    fun forMember(entries: List<DoseEntry>, memberId: String): List<DoseEntry> = entries
        .filter { it.memberId == memberId }
        .sortedByDescending { runCatching { Instant.parse(it.at).toEpochMilli() }.getOrDefault(0L) }

    /** The duplicate question for one medicine, answered from this device's log. */
    fun duplicate(entries: List<DoseEntry>, memberId: String, med: FamilyMed, now: Instant): FamilySafety.DuplicateCheck =
        FamilySafety.checkDuplicateAdministration(
            logs = forMember(entries, memberId).map { FamilySafety.DoseLog(it.id, it.memberId, it.medId, it.at) },
            childId = memberId,
            medId = med.id,
            minIntervalMinutes = duplicateWindowMinutes(med.hrs),
            nowMs = now.toEpochMilli()
        )
}
