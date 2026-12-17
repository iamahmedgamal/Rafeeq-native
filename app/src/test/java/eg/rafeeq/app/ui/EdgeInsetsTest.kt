package eg.rafeeq.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeInsetsTest {

    @Test fun fabClearsTabBarAtAnyNavHeight() {
        // Gesture bar (~24), 3-button (~48), no nav bar (0): gap is constant
        // because FAB and tab bar each count the nav inset exactly once.
        for (nav in listOf(0f, 24f, 48f)) {
            assertEquals(26f, EdgeClearance.fabGapAboveTabBarDp(nav), 0.001f)
            assertTrue(EdgeClearance.fabBottomDp(nav) > nav + EdgeClearance.TAB_BAR_HEIGHT_DP)
        }
    }

    @Test fun fabBottomCountsNavInsetOnce() {
        assertEquals(84f, EdgeClearance.fabBottomDp(0f), 0.001f)
        assertEquals(108f, EdgeClearance.fabBottomDp(24f), 0.001f)
        assertEquals(84f, EdgeClearance.fabBottomDp(-10f), 0.001f)
    }

    @Test fun contentClearanceSubtractsScaffoldPadding() {
        // Needed total 84+48+32=164 (Ahmed 17 Dec: the ask pill is 48dp); scaffold already applied tab bar+nav.
        assertEquals(164f, EdgeClearance.contentBottomClearanceDp(0f, 16f), 0.001f)
        assertEquals(82f, EdgeClearance.contentBottomClearanceDp(82f, 16f), 0.001f)
        // Scaffold padding beyond the need never goes negative or below min.
        assertEquals(16f, EdgeClearance.contentBottomClearanceDp(300f, 16f), 0.001f)
    }
}
