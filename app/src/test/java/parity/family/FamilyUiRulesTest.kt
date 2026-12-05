package parity.family

import eg.rafeeq.app.family.FamilyMember
import eg.rafeeq.app.family.VaccineRow
import eg.rafeeq.app.family.VaccineStage
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.family.ui.FamilyUi
import eg.rafeeq.app.family.ui.tabsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * The screen's own rules, taken from Family.jsx: the self member always exists, an adult member never
 * lands on the vaccination tab, a child outside the free selection is read-only, and a tick records its
 * date once. These are rule tests against the legacy source, not node fixtures.
 */
class FamilyUiRulesTest {

    private val child = FamilyMember(id = "c1", name = "طفل", relation = "طفل", birthDate = "2026-10-01")
    private val other = FamilyMember(id = "c2", name = "طفلة", relation = "طفلة", birthDate = "2024-05-01")
    private val wife = FamilyMember(id = "w1", name = "الزوجة", relation = "الزوجة", birthDate = "1995-03-01")
    private val stage = VaccineStage(
        "2m", 2, "شهرين",
        mandatory = listOf(VaccineRow("v1", "خماسي"), VaccineRow("v2", "فيتامين أ", supplement = true)),
        optional = listOf(VaccineRow("o1", "روتا"))
    )
    private val today = LocalDate.parse("2026-12-05")

    @Test
    fun selfMemberAlwaysExistsAndStaysFirst() {
        assertEquals("self", FamilyUi.ensureSelf(listOf(child)).first().id)
        val withSelf = FamilyUi.ensureSelf(listOf(FamilyMember("self", "أنا", "شخصي"), child))
        assertEquals(2, withSelf.size)
        assertEquals("self", withSelf.first().id)
    }

    @Test
    fun adultMemberNeverLandsOnTheVaccinationTab() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(wife))).select("w1")
        assertEquals(FamilyTab.MEDS, ui.tab)
        assertFalse(tabsFor(wife).contains(FamilyTab.VACCINES))
        assertTrue(tabsFor(child).contains(FamilyTab.VACCINES))
        assertEquals(9, FamilyTab.entries.size)
    }

    @Test
    fun childOutsideTheFreeSelectionIsReadOnly() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.locked)
        assertFalse(ui.editable)
        // An unbuilt section is not offered at all, so selecting it changes nothing.
        assertEquals(FamilyTab.EMERGENCY, ui.selectTab(FamilyTab.EMERGENCY).tab)
        // With two children and no free selection yet, neither one is editable, which is the legacy rule.
        assertTrue(ui.copy(selId = "c1").locked)
        assertTrue(ui.copy(selId = "c1", freeChildren = listOf("c1")).canEdit)
        assertTrue(ui.copy(pro = true).canEdit)
        assertEquals(listOf("c2"), ui.chooseFree("c2").freeChildren)
        assertTrue(ui.copy(selId = "c2", freeChildren = listOf("c2")).canEdit)
    }

    @Test
    fun vaccineTickRecordsTheDateOnce() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child)), selId = "c1")
        val ticked = ui.toggleVaccine("v1", today)
        assertEquals(listOf("v1"), ticked.active.vaccines)
        assertEquals("2026-12-05", ticked.active.vacMeta["v1"]?.get("date"))
        val unticked = ticked.toggleVaccine("v1", today)
        assertTrue(unticked.active.vaccines.isEmpty())
        assertEquals("2026-12-05", unticked.active.vacMeta["v1"]?.get("date"))
    }

    @Test
    fun aLockedMemberCannotTickVaccines() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child, other)), selId = "c2")
        assertTrue(ui.toggleVaccine("v1", today).active.vaccines.isEmpty())
    }

    @Test
    fun progressAndPastItemsIgnoreSupplementsAndTakenDoses() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child)), selId = "c1")
        assertEquals(0 to 1, ui.vaccineProgress(listOf(stage)))
        assertEquals(1, ui.pastItems(today, listOf(stage)).size)
        assertEquals("خماسي", ui.pastItems(today, listOf(stage)).first().name)
        assertEquals(listOf("v1"), ui.pastItems(today, listOf(stage)).map { it.id })
        val ticked = ui.toggleVaccine("v1", today)
        assertEquals(1 to 1, ticked.vaccineProgress(listOf(stage)))
        assertTrue(ticked.pastItems(today, listOf(stage)).isEmpty())
        assertEquals(0, ticked.dueVaccines(today, listOf(stage)))
        assertEquals(1, ui.dueVaccines(today, listOf(stage)))
    }

    @Test
    fun anAdultOwesNoVaccines() {
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(wife)), selId = "w1")
        assertEquals(0, ui.dueVaccines(today, listOf(stage)))
    }

    @Test
    fun onlyBuiltSectionsAreOffered() {
        val child = FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
        val ui = FamilyUi(members = FamilyUi.ensureSelf(listOf(child)), selId = "c1")
        assertEquals(
            FamilyTab.entries.toList(),
            tabsFor(child)
        )
        // Every section is built, so nothing can hide behind a marker: the built set is the whole enum.
        assertEquals(FamilyTab.entries.toSet(), eg.rafeeq.app.family.ui.BUILT_TABS)
        assertEquals(FamilyTab.VITALS, ui.selectTab(FamilyTab.VITALS).tab)
        assertEquals(FamilyTab.QA, ui.selectTab(FamilyTab.QA).tab)
        assertEquals(FamilyTab.MEDS, ui.selectTab(FamilyTab.MEDS).tab)
    }

    @Test
    fun aStoredTabThatIsNotInTheTreeFallsBackToAnOfferedOne() {
        val child = FamilyMember("c1", "طفل", "طفل", birthDate = "2026-10-01")
        val ui = FamilyUi.fromStored(listOf(child), selId = "c1", tabId = "not-a-section")
        assertTrue(tabsFor(ui.active).contains(ui.tab))
        assertEquals(FamilyTab.VACCINES, ui.tab)
    }

    @Test
    fun storedStateRepairsAMissingSelfAndUnknownTab() {
        val ui = FamilyUi.fromStored(listOf(child), selId = "missing", tabId = "nope")
        assertEquals("self", ui.members.first().id)
        assertEquals("self", ui.selId)
        // The self member is an adult, so the legacy adult rule moves the tab off the vaccination list.
        assertEquals(FamilyTab.MEDS, ui.tab)
    }
}
