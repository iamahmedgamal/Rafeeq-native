package parity.family

import eg.rafeeq.app.family.DoseEntry
import eg.rafeeq.app.family.FamilyJson
import eg.rafeeq.app.family.FamilyLogic
import eg.rafeeq.app.family.FamilyMed
import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.FamilyText
import eg.rafeeq.app.family.FeverEntry
import eg.rafeeq.app.family.GrowthEntry
import eg.rafeeq.app.family.InfantEntry
import eg.rafeeq.app.family.LabEntry
import eg.rafeeq.app.family.VitalReading
import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The member controls Family.jsx has above its tabs: edit, delete with its cascade, the self role, and the
 * relation list. The cascade test is the one that matters: a sibling's records must survive a delete.
 */
class FamilyMembersTest {

    private val self = FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21")
    private val child1 = FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
    private val child2 = FamilyMember("c2", "مريم", "طفلة", birthDate = "2024-03-04")

    private fun ui() = FamilyUi(
        members = listOf(self, child1, child2),
        selId = "c1",
        pro = true,
        meds = listOf(
            FamilyMed(id = "m1", memberId = "c1", name = "باراسيتامول", dose = "5 مل"),
            FamilyMed(id = "m2", memberId = "c2", name = "فيتامين د", dose = "قطرة")
        ),
        fevers = listOf(
            FeverEntry(id = "f1", memberId = "c1", temp = "38.2", at = "2026-12-01T20:00:00Z"),
            FeverEntry(id = "f2", memberId = "c2", temp = "37.4", at = "2026-12-02T09:00:00Z")
        ),
        growth = listOf(
            GrowthEntry(id = "g1", memberId = "c1", date = "2026-11-01", w = 9.2, h = 74.0),
            GrowthEntry(id = "g2", memberId = "c2", date = "2026-11-02", w = 13.1, h = 92.0)
        ),
        labs = listOf(
            LabEntry(id = "l1", memberId = "c1", name = "CBC", value = "11.2"),
            LabEntry(id = "l2", memberId = "c2", name = "Hb", value = "12.1")
        ),
        vitals = listOf(
            VitalReading(id = "v1", memberId = "c1", type = "temp", at = 1_800_000_000_000L),
            VitalReading(id = "v2", memberId = "c2", type = "temp", at = 1_800_000_100_000L)
        ),
        infantLogs = listOf(
            InfantEntry(id = "i1", childId = "c1", type = "feed", detail = "120 مل", ts = 1_800_000_000_000L),
            InfantEntry(id = "i2", childId = "c2", type = "sleep", detail = "", ts = 1_800_000_100_000L)
        ),
        doses = listOf(
            DoseEntry(id = "d1", memberId = "c1", medId = "m1", medName = "باراسيتامول", dose = "5 مل", note = "", at = "2026-12-01T20:10:00Z"),
            DoseEntry(id = "d2", memberId = "c2", medId = "m2", medName = "فيتامين د", dose = "قطرة", note = "", at = "2026-12-02T08:00:00Z")
        )
    )

    @Test
    fun deletingAMemberTakesTheirRecordsAndLeavesTheSiblings() {
        val after = ui().removeMember("c1")
        assertEquals(listOf("self", "c2"), after.members.map { it.id })
        assertEquals("the deleted member's records all go",
            listOf("m2"), after.meds.map { it.id })
        assertEquals(listOf("f2"), after.fevers.map { it.id })
        assertEquals(listOf("g2"), after.growth.map { it.id })
        assertEquals(listOf("l2"), after.labs.map { it.id })
        assertEquals(listOf("v2"), after.vitals.map { it.id })
        assertEquals(listOf("i2"), after.infantLogs.map { it.id })
        assertEquals(listOf("d2"), after.doses.map { it.id })
        assertTrue("nothing may be left filed against the deleted member",
            after.meds.none { it.memberId == "c1" } && after.fevers.none { it.memberId == "c1" } &&
                after.growth.none { it.memberId == "c1" } && after.labs.none { it.memberId == "c1" } &&
                after.vitals.none { it.memberId == "c1" } && after.doses.none { it.memberId == "c1" })
        assertTrue(after.infantLogs.none { it.childId == "c1" })
    }

    @Test
    fun deletingTheSelectedMemberSelectsWhoeverIsLeft() {
        val after = ui().removeMember("c1")
        assertEquals("self", after.selId)
        assertTrue(after.members.any { it.id == after.selId })
    }

    @Test
    fun deletingSomeoneElseLeavesTheSelectionAlone() {
        val after = ui().removeMember("c2")
        assertEquals("c1", after.selId)
        assertEquals(2, after.members.size)
    }

    @Test
    fun theLastMemberCannotBeDeleted() {
        val only = FamilyUi(members = listOf(self), selId = "self", pro = true)
        assertEquals(only, only.removeMember("self"))
        assertEquals(1, only.removeMember("self").members.size)
    }

    @Test
    fun theDeleteDialogNamesTheMember() {
        assertEquals("حذف فرد من الأسرة", FamilyText.DELETE_TITLE)
        assertEquals("هل تريد حذف يوسف وكل بياناته؟", FamilyText.deleteMessage("يوسف"))
        assertEquals("تأكيد", FamilyText.CONFIRM)
        assertEquals("إلغاء", FamilyText.CANCEL)
    }

    @Test
    fun editingAMemberKeepsTheIdAndTheVaccines() {
        val start = ui().copy(members = listOf(
            self,
            child1.copy(vaccines = listOf("v_bcg", "v_hbv0"), vacMeta = mapOf("v_bcg" to mapOf("date" to "2026-10-02"))),
            child2
        ))
        val after = start.updateMember("c1", "يوسف أحمد", "طفل", "", "2026-10-01")
        val edited = after.members.first { it.id == "c1" }
        assertEquals("يوسف أحمد", edited.name)
        assertEquals("طفل", edited.relation)
        assertEquals(listOf("v_bcg", "v_hbv0"), edited.vaccines)
        assertEquals("2026-10-02", edited.vacMeta["v_bcg"]?.get("date"))
        assertEquals(3, after.members.size)
    }

    @Test
    fun aPersonalMemberKeepsItsOwnRelation() {
        val after = ui().updateMember("self", "أحمد", "الزوج", "", "")
        assertEquals("شخصي", after.members.first { it.id == "self" }.relation)
        assertEquals("أحمد", after.members.first { it.id == "self" }.name)
        assertEquals("an empty birth date keeps the recorded one", "1996-12-21", after.members.first { it.id == "self" }.birthDate)
    }

    @Test
    fun anAdultRelationTakesTheTypedOne() {
        val after = ui().updateMember("c2", "مريم", "شخص بالغ", "جدي", "2024-03-04")
        assertEquals("جدي", after.members.first { it.id == "c2" }.relation)
    }

    @Test
    fun aRelationWithNothingTypedStaysAsChosen() {
        val after = ui().updateMember("c2", "مريم", "أخرى", "   ", "2024-03-04")
        assertEquals("أخرى", after.members.first { it.id == "c2" }.relation)
    }

    @Test
    fun aReadOnlyMemberCannotBeEdited() {
        val free = FamilyUi(members = listOf(self, child1, child2), selId = "c1", pro = false, freeChildren = listOf("c1"))
        val after = free.updateMember("c2", "اسم تاني", "طفلة", "", "")
        assertEquals("a child outside the free selection is read only", "مريم", after.members.first { it.id == "c2" }.name)
        assertEquals("اسم جديد", free.updateMember("c1", "اسم جديد", "طفل", "", "").members.first { it.id == "c1" }.name)
    }

    @Test
    fun aFreeBuildCannotTurnAChildIntoAnAdultRelation() {
        val free = FamilyUi(members = listOf(self, child1), selId = "c1", pro = false, freeChildren = listOf("c1"))
        val after = free.updateMember("c1", "يوسف", "أب", "", "2026-10-01")
        assertEquals("طفل", after.members.first { it.id == "c1" }.relation)
    }

    @Test
    fun theRelationListIsLegacysEightInOrder() {
        assertEquals(
            listOf("طفل", "طفلة", "الزوجة", "الزوج", "أب", "أم", "شخص بالغ", "أخرى"),
            FamilyLogic.RELATIONS
        )
        assertEquals("شخص بالغ / قريب", FamilyLogic.relationLabel("شخص بالغ"))
        assertEquals("أخرى", FamilyLogic.relationLabel("أخرى"))
        assertTrue(FamilyLogic.takesCustomRelation("شخص بالغ"))
        assertTrue(FamilyLogic.takesCustomRelation("أخرى"))
        assertFalse(FamilyLogic.takesCustomRelation("طفل"))
        assertEquals(listOf("شخصي", "الزوج", "الزوجة", "أب", "أم"), FamilyLogic.SELF_ROLES)
    }

    @Test
    fun theSelfRoleOnlyTakesTheFiveOfferedValues() {
        assertEquals("الزوجة", ui().setSelfRole("الزوجة").selfRole)
        assertEquals("شخصي", ui().setSelfRole("مدير").selfRole)
    }

    @Test
    fun theStringsThisRoundTouchedAreLegacys() {
        assertEquals("أيوه، اتاخدت فعلًا", FamilyText.CONFIRM_PAST)
        assertEquals("لا توجد قراءات حرارة أو جرعات مسجلة بعد لهذا الفرد", FamilyText.FEVER_EMPTY)
        assertEquals("بدون تذكير لإعادة القياس", FamilyText.remindLabel(0))
        assertEquals("تذكير لإعادة القياس بعد ساعتين", FamilyText.remindLabel(2))
        assertEquals("تذكير لإعادة القياس بعد 4 ساعات", FamilyText.remindLabel(4))
        assertEquals("تذكير لإعادة القياس بعد 6 ساعات", FamilyText.remindLabel(6))
        assertEquals(
            "اختار الطفل النشط في الباقة المجانية. باقي الملفات محفوظة للقراءة والتصدير والحذف.",
            FamilyText.freeChildPrompt(1)
        )
        assertEquals(
            "اختار لحد 3 أطفال نشطين. باقي الملفات محفوظة للقراءة والتصدير والحذف.",
            FamilyText.freeChildPrompt(3)
        )
    }

    @Test
    fun theFreeChildChooserKeepsThePlanLimit() {
        val free = FamilyUi(members = listOf(self, child1, child2), selId = "c1", pro = false)
        assertEquals(listOf("c1"), free.chooseFree("c1").freeChildren)
        assertEquals("one free child means the newer choice replaces the older one",
            listOf("c2"), free.chooseFree("c1").chooseFree("c2").freeChildren)
        assertEquals(listOf("c2"), free.chooseFree("c1").chooseFree("c2").activeFree)
    }

    // ---- step 2: stop and resume, and the course length that was being dropped ----

    @Test
    fun aSupplementStopsAndResumesAndACourseDoesNot() {
        val base = FamilyUi(
            members = listOf(self, child1), selId = "c1", pro = true,
            meds = listOf(
                FamilyMed(id = "s1", memberId = "c1", name = "فيتامين د", hrs = 24, ongoing = true),
                FamilyMed(id = "k1", memberId = "c1", name = "أوجمنتين", hrs = 12, days = 5, total = 10)
            )
        )
        val stopped = base.toggleStopped("s1")
        assertTrue(stopped.meds.first { it.id == "s1" }.stopped)
        assertFalse(stopped.toggleStopped("s1").meds.first { it.id == "s1" }.stopped)
        assertFalse("a timed course cannot be paused", stopped.toggleStopped("k1").meds.first { it.id == "k1" }.stopped)
    }

    @Test
    fun aLockedMemberCannotStopASupplement() {
        val locked = FamilyUi(
            members = listOf(self, child1, child2), selId = "c1", pro = false, freeChildren = listOf("c2"),
            meds = listOf(FamilyMed(id = "s1", memberId = "c1", name = "فيتامين د", ongoing = true))
        )
        assertFalse(locked.toggleStopped("s1").meds.first().stopped)
    }

    @Test
    fun theCourseLengthSurvivesTheRoundTrip() {
        val meds = listOf(
            FamilyMed(
                id = "m1", memberId = "c1", name = "أوجمنتين", dose = "5 مل", hrs = 12, days = 5, total = 10,
                doctor = "د. سامي", diag = "التهاب أذن"
            )
        )
        val back = FamilyJson.readMeds(FamilyJson.writeMeds(meds))
        assertEquals("the course length was being dropped on every save", 5, back.first().days)
        assertEquals(10, back.first().total)
        assertEquals(12, back.first().hrs)
        assertEquals("the doctor the parent typed has to survive too", "د. سامي", back.first().doctor)
        assertEquals("التهاب أذن", back.first().diag)
    }

    @Test
    fun theDailyDoseCountFollowsTheInterval() {
        assertEquals(FamilyLogic.DailyDoses(3, 2, 1), FamilyLogic.dailyDoses(FamilyMed(id = "a", memberId = "c1", hrs = 8, taken = 4, ongoing = true)))
        assertEquals(FamilyLogic.DailyDoses(2, 2, 1), FamilyLogic.dailyDoses(FamilyMed(id = "b", memberId = "c1", hrs = 12, days = 5, taken = 3)))
        assertEquals(FamilyLogic.DailyDoses(1, 5, 0), FamilyLogic.dailyDoses(FamilyMed(id = "c", memberId = "c1", hrs = 24, days = 5, taken = 4)))
        assertEquals(FamilyLogic.DailyDoses(3, 1, 0), FamilyLogic.dailyDoses(FamilyMed(id = "d", memberId = "c1", hrs = 0)))
    }

    @Test
    fun theMedicineCardLinesAreLegacys() {
        assertEquals("كل 8 ساعة · تم أخذ 2 جرعة", FamilyText.medOngoingLine(8, 2))
        assertEquals("كل 12 ساعات لمدة 5 أيام (2 من 10 جرعة)", FamilyText.medCourseLine(12, 5, 2, 10))
        assertEquals("الجرعة الجاية: 08:00", FamilyText.nextDoseLine("08:00"))
        assertEquals("آخر جرعة اتاخدت: 20:00", FamilyText.lastDoseLine("20:00"))
        assertEquals("متابعة الجرعات اليومية · اليوم 2", FamilyText.dailyDosesLine(true, 2, 0))
        assertEquals("متابعة الجرعات اليومية · يوم 2 من 5", FamilyText.dailyDosesLine(false, 2, 5))
        assertEquals("مستمر يومياً (فيتامين/مكمل)", FamilyText.SUPPLEMENT_ONGOING)
        assertEquals("مكمل متوقف", FamilyText.SUPPLEMENT_STOPPED)
        assertEquals("إيقاف المكمل", FamilyText.STOP_SUPPLEMENT)
        assertEquals("إعادة تفعيل", FamilyText.RESUME_SUPPLEMENT)
    }
}
