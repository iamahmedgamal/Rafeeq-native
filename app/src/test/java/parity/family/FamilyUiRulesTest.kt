package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.ui.BUILT_TABS
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.family.ui.tabsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The screen's own rules, taken from Family.jsx: the self member always exists, a child outside the free
 * selection is read-only, and only the sections that are built are offered. These are rule tests against
 * the legacy source, not node fixtures.
 *
 * The vaccination rules left with the vaccination section on 12 Dec 2026: the tick, the progress count,
 * the past-doses list and the adult rule that moved the tab off it all described a section the screen no
 * longer has.
 */
class FamilyUiRulesTest {

    private val child = FamilyMember(id = "c1", name = "طفل", relation = "طفل", birthDate = "2026-10-01")
    private val other = FamilyMember(id = "c2", name = "طفلة", relation = "طفلة", birthDate = "2024-05-01")
    private val wife = FamilyMember(id = "w1", name = "الزوجة", relation = "الزوجة", birthDate = "1995-03-01")

    @Test
    fun selfMemberAlwaysExistsAndStaysFirst() {
        assertEquals("self", FamilyUi.ensureSelf(listOf(child)).first().id)
        val withSelf = FamilyUi.ensureSelf(listOf(FamilyMember("self", "أنا", "شخصي"), child))
        assertEquals(2, withSelf.size)
        assertEquals("self", withSelf.first().id)
    }

    @Test
    fun childOutsideTheFreeSelectionIsReadOnly() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.locked)
        assertFalse(ui.editable)
        // With two children and no free selection yet, neither one is editable, which is the legacy rule.
        assertTrue(ui.copy(selId = "c1").locked)
        assertTrue(ui.copy(selId = "c1", freeChildren = listOf("c1")).canEdit)
        assertTrue(ui.copy(pro = true).canEdit)
        assertEquals(listOf("c2"), ui.chooseFree("c2").freeChildren)
        assertTrue(ui.copy(selId = "c2", freeChildren = listOf("c2")).canEdit)
    }

    @Test
    fun onlyBuiltSectionsAreOffered() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child)), selId = "c1")
        assertEquals(listOf(FamilyTab.GROWTH, FamilyTab.QA), tabsFor())
        assertEquals(FamilyTab.entries.toSet(), BUILT_TABS)
        assertEquals(FamilyTab.QA, ui.selectTab(FamilyTab.QA).tab)
        assertEquals(FamilyTab.GROWTH, ui.selectTab(FamilyTab.GROWTH).tab)
    }

    @Test
    fun aStoredTabThatIsNotInTheTreeFallsBackToAnOfferedOne() {
        val ui = FamilyUi.fromStored(listOf(child), selId = "c1", tabId = "not-a-section")
        assertTrue(tabsFor().contains(ui.tab))
        assertEquals(FamilyTab.GROWTH, ui.tab)
    }

    @Test
    fun storedStateRepairsAMissingSelfAndUnknownTab() {
        val ui = FamilyUi.fromStored(listOf(child), selId = "missing", tabId = "nope")
        assertEquals("self", ui.members.first().id)
        assertEquals("self", ui.selId)
        assertEquals(FamilyTab.GROWTH, ui.tab)
        // The wife is still a member; nothing about her changed when the medical sections left.
        assertEquals("الزوجة", FamilyUi.ensureSelf(listOf(wife)).last().relation)
    }
}
