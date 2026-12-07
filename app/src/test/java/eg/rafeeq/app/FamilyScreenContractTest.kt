package eg.rafeeq.app

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.family.ui.tabsFor
import eg.rafeeq.app.family.ui.vaccineCountLabel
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
        assertEquals(tabsFor(ui.active).first(), ui.tab)
        assertEquals(FamilyTab.GROWTH, FamilyUi.fromStored(members, "c1", "growth").tab)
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
    @Test
    fun emergencyEntryCanOpenTheExistingEmergencySection() {
        val ui = FamilyUi.fromStored(members, null, FamilyTab.EMERGENCY.id)
        assertEquals(FamilyTab.EMERGENCY, ui.tab)
        assertTrue(tabsFor(ui.active).contains(FamilyTab.EMERGENCY))
    }

    @Test
    fun theVaccineCountReadsInWords() {
        val label = vaccineCountLabel(0, 18)
        assertTrue("no digits-and-slash pair: $label", !label.contains("/"))
        assertTrue("the total comes first: $label", label.indexOf("18") < label.indexOf("0"))
        assertTrue("it says how many are compulsory: $label", label.contains("18 جرعة إجبارية"))
        assertTrue("it says how many are recorded: $label", label.contains("0 مسجّلة"))
    }
}
