package parity.family

import eg.rafeeq.app.family.DoseEntry
import eg.rafeeq.app.family.FamilyDoseLog
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The device-side dose log: the window rule taken from legacy's household block, the fallback to the
 * prescribed dose, and the duplicate warning that is the reason the log exists.
 */
class FamilyDoseLogTest {

    private val now = Instant.parse("2026-12-05T10:00:00Z")
    private val med = FamilyMed(id = "m1", memberId = "c1", name = "باراسيتامول", dose = "5 مل", hrs = 8)
    private val child = FamilyMember(id = "c1", name = "يوسف", relation = "طفل", birthDate = "2025-06-01")
    private val sibling = FamilyMember(id = "c2", name = "مريم", relation = "طفلة", birthDate = "2024-05-01")

    @Test
    fun theWindowIsHalfTheIntervalAndNeverUnderAnHour() {
        assertEquals(240, FamilyDoseLog.duplicateWindowMinutes(8))
        assertEquals(120, FamilyDoseLog.duplicateWindowMinutes(4))
        assertEquals(60, FamilyDoseLog.duplicateWindowMinutes(1))
        assertEquals(60, FamilyDoseLog.duplicateWindowMinutes(0))
    }

    @Test
    fun anEmptyDoseFallsBackToThePrescribedOne() {
        val blank = FamilyDoseLog.add(emptyList(), "c1", med, "  ", "  ", now, "d1")
        assertEquals("5 مل", blank?.dose)
        assertEquals("", blank?.note)
        val typed = FamilyDoseLog.add(emptyList(), "c1", med, " 7.5 مل ", " بعد الأكل ", now, "d2")
        assertEquals("7.5 مل", typed?.dose)
        assertEquals("بعد الأكل", typed?.note)
        // Nothing to record without a dose anywhere, and nothing without a member.
        assertNull(FamilyDoseLog.add(emptyList(), "c1", med.copy(dose = ""), " ", "", now, "d3"))
        assertNull(FamilyDoseLog.add(emptyList(), " ", med, "5 مل", "", now, "d4"))
    }

    @Test
    fun theLogShowsOneMemberNewestFirst() {
        val entries = listOf(
            DoseEntry("d1", "c1", "m1", "باراسيتامول", "5 مل", "", "2026-12-05T08:00:00Z"),
            DoseEntry("d2", "c2", "m1", "باراسيتامول", "5 مل", "", "2026-12-05T09:30:00Z"),
            DoseEntry("d3", "c1", "m1", "باراسيتامول", "5 مل", "", "2026-12-05T09:00:00Z")
        )
        assertEquals(listOf("d3", "d1"), FamilyDoseLog.forMember(entries, "c1").map { it.id })
        assertEquals(listOf("d2"), FamilyDoseLog.forMember(entries, "c2").map { it.id })
    }

    @Test
    fun aSecondDoseInsideTheWindowIsFlaggedAndTheOtherChildsIsNot() {
        val first = FamilyDoseLog.add(emptyList(), "c1", med, "", "", now.minusSeconds(30 * 60), "d1")!!
        val check = FamilyDoseLog.duplicate(listOf(first), "c1", med, now)
        assertTrue(check.duplicate)
        assertEquals(30L, check.minutesAgo)
        // Same medicine, other member: no warning for this one.
        assertFalse(FamilyDoseLog.duplicate(listOf(first), "c2", med, now).duplicate)
        // Same member, other medicine: no warning either.
        assertFalse(FamilyDoseLog.duplicate(listOf(first), "c1", med.copy(id = "m2"), now).duplicate)
        // Past the window it is a new dose, not a duplicate.
        val old = FamilyDoseLog.add(emptyList(), "c1", med, "", "", now.minusSeconds(5 * 3600), "d2")!!
        assertFalse(FamilyDoseLog.duplicate(listOf(old), "c1", med, now).duplicate)
    }

    @Test
    fun aReadOnlyMemberCannotRecordADose() {
        val other = FamilyMember(id = "c2", name = "مريم", relation = "طفلة", birthDate = "2024-05-01")
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2", meds = listOf(med.copy(memberId = "c2")))
        assertTrue(ui.locked)
        val after = ui.recordDose(med.copy(memberId = "c2"), "5 مل", "", now, "d9")
        assertEquals(0, after.doses.size)
        // The same write goes through once the member is the free child.
        val free = ui.copy(freeChildren = listOf("c2"))
        assertEquals(1, free.recordDose(med.copy(memberId = "c2"), "5 مل", "", now, "d9").doses.size)
    }

    @Test
    fun aRecordedDoseCarriesTheMedicineAndTheTime() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child)), selId = "c1")
        val after = ui.recordDose(med, "", "بعد الأكل", now, "d5")
        assertEquals(1, after.doses.size)
        val entry = after.doses.first()
        assertEquals("m1", entry.medId)
        assertEquals("باراسيتامول", entry.medName)
        assertEquals("5 مل", entry.dose)
        assertEquals("بعد الأكل", entry.note)
        assertEquals(now.toString(), entry.at)
        assertEquals(listOf("d5"), after.memberDoses.map { it.id })
    }
}
