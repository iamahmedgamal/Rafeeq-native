package eg.rafeeq.app.mushaf

import org.junit.Assert.*
import org.junit.Test

class MushafVerifiedPackCardTest {
    @Test fun staleCompleteCannotHide570Stored() {
        // Previous arguments represented a stale terminal Complete(604) and actual disk 570.
        assertFalse(MushafPackLogic.showDownloadCard(570, 604, false, false))
        val card = MushafPackLogic.verifiedCard(570, false)
        assertEquals(570, card.cachedPages)
        assertEquals(34, card.missingPages)
        assertTrue(card.showDownloadCard)
    }
    @Test fun verifiedEmptyIsNotUnknownAndCannotTrustOldComplete() {
        val zero = MushafPackLogic.verifiedCard(0, false)
        assertEquals(0, zero.cachedPages)
        assertEquals(604, zero.missingPages)
        assertTrue(zero.showDownloadCard)
        val unknown = MushafPackLogic.verifiedCard(null, false)
        assertNull(unknown.cachedPages)
        assertNull(unknown.missingPages)
        assertTrue(unknown.showDownloadCard)
    }
    @Test fun verifiedCompleteHidesOnlyIdleCard() {
        assertFalse(MushafPackLogic.verifiedCard(604, false).showDownloadCard)
        assertTrue(MushafPackLogic.verifiedCard(604, true).showDownloadCard)
    }
    @Test fun progressDoesNotInventVerifiedCount() {
        val card = MushafPackLogic.verifiedCard(570, true)
        assertEquals(570, card.cachedPages)
        assertTrue(card.showDownloadCard)
        assertEquals(34, card.missingPages)
    }
    @Test fun outOfRangeValidationIsClamped() {
        assertEquals(604, MushafPackLogic.verifiedCard(999, false).cachedPages)
        assertEquals(0, MushafPackLogic.verifiedCard(-1, false).cachedPages)
    }
}
