package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.InfantEntry
import eg.rafeeq.app.family.InfantLog
import eg.rafeeq.app.family.ui.FamilyUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The quick infant log against InfantTracker.jsx (2.10.53): the cap, the 24-hour counts, the timer text. */
class InfantLogTest {

    private val now = 1_796_000_000_000L
    private val child = FamilyMember(id = "c1", name = "يوسف", relation = "طفل", birthDate = "2025-06-01")
    private val other = FamilyMember(id = "c2", name = "مريم", relation = "طفلة", birthDate = "2024-05-01")

    private fun entry(id: String, type: String, minutesAgo: Long, childId: String = "c1") =
        InfantEntry(id, childId, type, InfantLog.labelFor(type), now - minutesAgo * 60_000L)

    @Test
    fun aNewEntryGoesOnTopAndTheListStopsAtTwoHundred() {
        val full = (1..InfantLog.MAX).map { entry("e$it", "feed", it.toLong()) }
        val next = InfantLog.add(full, entry("new", "diaper", 0))
        assertEquals(InfantLog.MAX, next.size)
        assertEquals("new", next.first().id)
        assertEquals("e1", next[1].id)
        // The oldest entry is the one that falls off the end.
        assertTrue(next.none { it.id == "e" + InfantLog.MAX })
    }

    @Test
    fun theCountsAreTheLastDayForOneChildOnly() {
        val entries = listOf(
            entry("a", "feed", 10),
            entry("b", "feed", 23 * 60),
            entry("c", "feed", 25 * 60),
            entry("d", "diaper", 5),
            entry("e", "sleep", 60),
            entry("f", "feed", 1, childId = "c2")
        )
        val counts = InfantLog.counts(entries, "c1", now)
        assertEquals(2, counts.feeds)
        assertEquals(1, counts.diapers)
        assertEquals(1, counts.sleeps)
        // The sibling's feed is not this child's.
        assertEquals(1, InfantLog.counts(entries, "c2", now).feeds)
    }

    @Test
    fun aStoppedTimerIsAtLeastOneMinuteAndCarriesItsNote() {
        assertEquals("رضاعة (1 دقيقة)", InfantLog.feedDetail(now - 10_000, now, ""))
        assertEquals("رضاعة (12 دقيقة)", InfantLog.feedDetail(now - 12 * 60_000, now, ""))
        assertEquals("رضاعة (12 دقيقة) · شمال", InfantLog.feedDetail(now - 12 * 60_000, now, " شمال "))
        assertEquals("حرارة: 37.2°", InfantLog.tempDetail(" 37.2 "))
    }

    @Test
    fun theTimerFaceIsMinutesAndSeconds() {
        assertEquals("00:00", InfantLog.timerText(0))
        assertEquals("00:59", InfantLog.timerText(59))
        assertEquals("01:00", InfantLog.timerText(60))
        assertEquals("61:05", InfantLog.timerText(3665))
    }

    @Test
    fun theFourLabelsAreTheLegacyWords() {
        assertEquals("رضاعة", InfantLog.labelFor("feed"))
        assertEquals("حفاضة", InfantLog.labelFor("diaper"))
        assertEquals("نوم", InfantLog.labelFor("sleep"))
        assertEquals("حرارة", InfantLog.labelFor("temp"))
        assertEquals("other", InfantLog.labelFor("other"))
    }

    @Test
    fun aReadOnlyChildGetsNoNewEntry() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.locked)
        assertEquals(0, ui.addInfant("feed", "رضاعة سريعة", now, "i1").infantLogs.size)
        val free = ui.copy(freeChildren = listOf("c2"))
        val after = free.addInfant("feed", "رضاعة سريعة", now, "i1")
        assertEquals(1, after.infantLogs.size)
        assertEquals("c2", after.infantLogs.first().childId)
        assertEquals(0, after.removeInfant("i1").infantLogs.size)
    }
}
