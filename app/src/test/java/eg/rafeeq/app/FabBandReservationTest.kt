package eg.rafeeq.app

import eg.rafeeq.app.ui.EdgeClearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The band above the tab bar belongs to the floating «اسأل رفيق» pill, so it is reserved exactly where the pill
 * is drawn and it paints the bar's own surface.
 *
 * Ahmed, 22 Dec: a strip showed under the content. Two things made it possible. The shell reserved the band on
 * every screen, including the full-screen Mushaf page the pill is not even composed on, and the band painted
 * `MaterialTheme.colorScheme.background` while the bar under it painted its own kit surface — two expressions
 * for one strip of screen, free to disagree.
 *
 * The arithmetic is asserted here, the decision is asserted here, and the two source shapes that caused the
 * defect are refused by name so they cannot come back.
 */
class FabBandReservationTest {

    /**
     * The band follows the pill, and it is the pill's own pair (muse, 23 Dec, final ruling): 48dp touch target +
     * 24dp gap = 72dp while the pill is on screen, and 24dp of breathing room once scrolling has hidden it — the
     * pill hides as you scroll down, so a permanent 72dp was a strip of nothing under the content.
     *
     * There is no fourth number: the band and the pill's bottom are built from FAB_TOUCH_DP and FAB_GAP_DP, and the
     * home pill uses the same FAB_GAP_DP as every other screen.
     */
    @Test fun theBandFollowsThePill() {
        assertEquals(24f, EdgeClearance.FAB_GAP_DP, 0f)
        assertEquals(EdgeClearance.FAB_TOUCH_DP + EdgeClearance.FAB_GAP_DP, EdgeClearance.FAB_BAND_DP, 0f)
        assertEquals(72f, EdgeClearance.FAB_BAND_DP, 0f)
        assertEquals(72f, EdgeClearance.fabBandFor(pillVisible = true), 0f)
        assertEquals(24f, EdgeClearance.FAB_BAND_NO_PILL_DP, 0f)
        assertEquals(24f, EdgeClearance.fabBandFor(pillVisible = false), 0f)
    }

    @Test fun aPlainTabWithThePillReservesTheBand() {
        assertTrue(EdgeClearance.fabBandReserved("services", mushafReaderOpen = false, askEnabled = true, tutorialOpen = false))
        assertTrue(EdgeClearance.fabBandReserved("transit", mushafReaderOpen = false, askEnabled = true, tutorialOpen = false))
        assertTrue(EdgeClearance.fabBandReserved("worship", mushafReaderOpen = false, askEnabled = true, tutorialOpen = false))
    }

    /**
     * Home reserves the band too (22 Dec): the pill stands inside it. Leaving home out is what put the pill on top
     * of the «مصروفات» card — home's own pill is positioned from the content's bottom edge, so with no band there
     * was nothing between the content and the tab bar for it to stand in.
     */
    @Test fun homeReservesTheBandItsOwnPillStandsIn() {
        assertTrue(EdgeClearance.fabBandReserved("home", mushafReaderOpen = false, askEnabled = true, tutorialOpen = false))
    }

    @Test fun thePermissionsIntroHasNoPill() {
        assertFalse(EdgeClearance.fabBandReserved("perms", mushafReaderOpen = false, askEnabled = true, tutorialOpen = false))
    }

    /** The reader is a full-screen page: it was the screen where the band showed as a light strip under the page. */
    @Test fun theMushafReaderKeepsTheWholeViewport() {
        assertFalse(EdgeClearance.fabBandReserved("worship", mushafReaderOpen = true, askEnabled = true, tutorialOpen = false))
    }

    @Test fun aDisabledAskSectionHasNothingToFloat() {
        assertFalse(EdgeClearance.fabBandReserved("services", mushafReaderOpen = false, askEnabled = false, tutorialOpen = false))
    }

    @Test fun theGuideCoversThePillSoTheBandIsNotReserved() {
        assertFalse(EdgeClearance.fabBandReserved("services", mushafReaderOpen = false, askEnabled = true, tutorialOpen = true))
    }

    private fun source(path: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, path).readText()
    }

    /**
     * The shell draws no strip at all now (main, 23 Dec, from Ahmed's video 00:04-00:14: «شريط فاضي ضخم بيقص
     * المحتوى»). The pill floats over the content — Ahmed's own rule, «الـR العائم ده عادي وثابت» — so the band that
     * used to keep it off the content was protecting nobody and was costing 72dp of every screen.
     *
     * What must survive is the clearance: the last row still has to reach the top of the bar, so the padding moved
     * into the scrollers themselves. Both halves are asserted here, because either one alone is a broken screen.
     */
    @Test fun theShellDrawsNoBandAndTheScrollersCarryTheClearance() {
        val appHost = source("eg/rafeeq/app/nav/AppHost.kt")
        val kit = source("eg/rafeeq/app/ui/kit/Kit.kt")
        val home = source("eg/rafeeq/app/ui/home/HomeScreen.kt")
        val tabBar = source("eg/rafeeq/app/ui/home/TabBar.kt")
        assertFalse(
            "the shell must not reserve a solid band under the content",
            appHost.contains("Spacer(Modifier.fillMaxWidth().height(fabBandDp)"),
        )
        assertFalse(
            "the shell must not compute a band height at all",
            appHost.contains("fabBandDp"),
        )
        assertTrue(
            "RafeeqTabBar still paints itself with its own surface",
            tabBar.contains("color = tabBarSurface()"),
        )
        assertTrue(
            "ScreenScaffold pads its own scroll by the pill's band when the screen carries the pill",
            kit.contains("if (bottomClearance) (eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP + 8f).dp"),
        )
        assertTrue(
            "home pads its own scroll by the same band",
            home.contains("bottom = (eg.rafeeq.app.ui.EdgeClearance.FAB_BAND_DP + 8f).dp)"),
        )
    }
}
