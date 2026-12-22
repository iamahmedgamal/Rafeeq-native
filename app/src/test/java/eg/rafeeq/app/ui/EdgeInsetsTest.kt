package eg.rafeeq.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeInsetsTest {

    @Test fun thePillStandsAboveWhateverTheBarMeasures() {
        // The bar's height is its content, and its labels are capped at 1.3x, so the number is measured at runtime
        // (EdgeClearance.TabBarMetrics) instead of assumed. This is the function the pill's placement calls: for any
        // bar the app can draw - 44dp with small labels, 58dp at the default scale, 62dp at 1.3x, and a deliberately
        // absurd 96dp - the padding is the bar plus the gap, never less than the bar.
        for (bar in listOf(0f, 44f, 57f, 58f, 62f, 80f, 96f)) {
            assertEquals(bar + EdgeClearance.FAB_GAP_DP, EdgeClearance.fabBottomPaddingDp(bar), 0.001f)
            assertTrue("a ${bar}dp bar would be covered", EdgeClearance.fabBottomPaddingDp(bar) > bar)
        }
    }

    @Test fun aNegativeMeasurementNeverPullsThePillDown() {
        assertEquals(EdgeClearance.FAB_GAP_DP, EdgeClearance.fabBottomPaddingDp(-10f), 0.001f)
    }

    @Test fun contentClearanceSubtractsScaffoldPadding() {
        // Needed total 72+48+32=152 (44dp visual circle in a 48dp touch target); scaffold applied tab bar+nav.
        assertEquals(152f, EdgeClearance.contentBottomClearanceDp(0f, 16f), 0.001f)
        assertEquals(70f, EdgeClearance.contentBottomClearanceDp(82f, 16f), 0.001f)
        // Scaffold padding beyond the need never goes negative or below min.
        assertEquals(16f, EdgeClearance.contentBottomClearanceDp(300f, 16f), 0.001f)
    }
}
