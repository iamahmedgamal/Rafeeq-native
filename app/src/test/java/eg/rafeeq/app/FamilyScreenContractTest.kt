package eg.rafeeq.app

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.family.ui.tabsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The family screen's two contract points that a render alone cannot prove. */
class FamilyScreenContractTest {

    private val members = listOf(
        FamilyMember("self", "أنا", "شخصي", birthDate = "1996-12-21"),
        FamilyMember("c1", "يوسف", "طفل", birthDate = "2026-10-01")
    )

    /** initialSel exists for renders only: with no selection the screen must open on the first member, as before. */
    @Test
    fun theDefaultSelectionIsStillTheFirstMember() {
        val ui = FamilyUi.fromStored(members, null, null)
        assertEquals("self", ui.selId)
        assertEquals("self", ui.active.id)
    }

    /** The default tab is the member's first offered section, exactly as before the parameter existed. */
    @Test
    fun theDefaultTabIsStillTheFirstOfferedSection() {
        val ui = FamilyUi.fromStored(members, null, null)
        assertEquals(tabsFor().first(), ui.tab)
        // The tab has one section now; a stored id for a section that is gone lands on it.
        assertEquals(FamilyTab.QA, FamilyUi.fromStored(members, "c1", "growth").tab)
    }

    /** A render may ask for another member, and only a member that exists is accepted. */
    @Test
    fun anExplicitSelectionIsHonouredAndAnUnknownOneFallsBack() {
        assertEquals("c1", FamilyUi.fromStored(members, "c1", null).active.id)
        assertEquals("self", FamilyUi.fromStored(members, "nobody", null).active.id)
    }

    /**
     * The count is words, not "0 / 18": a slash between two numbers in Arabic reads in whichever order the
     * bidi algorithm picks, and "18 / 0" reads as eighteen doses given. Words cannot be reversed.
     */
}
