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
     * The band follows the pill (muse, 23 Dec, with numbers): 44dp circle + 12dp margin + 8dp gap = 64dp while the
     * pill is on screen, and 24dp of breathing room once scrolling has hidden it - the pill hides as you scroll
     * down, so a permanent 72dp was a strip of nothing under the content.
     *
     * The old pin was the single 72 (48 touch target + 24 gap), which held the pill's footprint even when the pill
     * was not there.
     */
    @Test fun theBandFollowsThePill() {
        assertEquals(64f, EdgeClearance.FAB_BAND_PILL_DP, 0f)
        assertEquals(24f, EdgeClearance.FAB_BAND_NO_PILL_DP, 0f)
        assertEquals(64f, EdgeClearance.fabBandFor(pillVisible = true), 0f)
        assertEquals(24f, EdgeClearance.fabBandFor(pillVisible = false), 0f)
        // 44 + 12 + 8, spelled out so a changed circle or margin moves this number too.
        assertEquals(64f, EdgeClearance.FAB_SIZE_DP + 12f + 8f, 0f)
        // 62 was 72 + 48 - 58: the pill's offset above a FIXED bar height, and 72 is the pair that ignored the
        // hidden state. Neither may come back.
        assertNotEquals(62f, EdgeClearance.FAB_BAND_PILL_DP)
        assertNotEquals(72f, EdgeClearance.FAB_BAND_PILL_DP)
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

    /** One expression for the bar and the band: the shell paints the band with the bar's own surface. */
    @Test fun theBandPaintsTheTabBarSurface() {
        val appHost = source("eg/rafeeq/app/nav/AppHost.kt")
        val tabBar = source("eg/rafeeq/app/ui/home/TabBar.kt")
        assertTrue("AppHost must paint the reserved band with tabBarSurface()", appHost.contains("tabBarSurface()"))
        assertTrue("RafeeqTabBar must paint itself with the same tabBarSurface()", tabBar.contains("color = tabBarSurface()"))
        assertTrue(
            "the band is reserved behind a condition, never unconditionally",
            appHost.contains("if (askPillHere) Spacer("),
        )
        assertFalse(
            "the band must not be an always-on padding that paints the screen background",
            appHost.contains("padding(bottom = fabBandDp).fillMaxSize()"),
        )
    }
}
