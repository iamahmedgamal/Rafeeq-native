package eg.rafeeq.app.ui.kit

import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.EdgeClearance
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The keyboard must not be paid for twice (main, 24 Dec): with the IME open `.imePadding()` has already
 * lifted the content by the keyboard's height, so the reserve is one step - never the FAB band on top of
 * it. Ahmed's composer frame 233900339 was the white strip this rule removes.
 */
class ContentBottomReserveTest {

    @Test fun withTheKeyboardUpTheReserveIsOneStepEvenWithClearance() {
        assertEquals(RafeeqSpacing.sm, contentBottomReserve(imeOpen = true, bottomClearance = true))
        assertEquals(RafeeqSpacing.sm, contentBottomReserve(imeOpen = true, bottomClearance = false))
    }

    @Test fun withoutTheKeyboardTheClearanceIsTheFabBand() {
        assertEquals(EdgeClearance.FAB_BAND_DP.dp, contentBottomReserve(imeOpen = false, bottomClearance = true))
    }

    @Test fun hiddenFabLeavesOnlyTheGapAndAChildScrollNeverReservesAFixedBand() {
        assertEquals(24.dp, contentBottomReserve(imeOpen = false, bottomClearance = true, pillVisible = false))
        for (keyboard in listOf(false, true)) {
            for (clearance in listOf(false, true)) {
                assertEquals(0.dp, contentBottomReserve(imeOpen = keyboard,
                    bottomClearance = clearance, scrollOwner = false))
            }
        }
    }

    @Test fun withoutTheKeyboardAndWithoutClearanceItIsSixteen() {
        assertEquals(16.dp, contentBottomReserve(imeOpen = false, bottomClearance = false))
    }
}
