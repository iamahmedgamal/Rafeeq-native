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
    @Test fun aRunInFlightNeverNamesAGap() {
        // The 495 frame (main, 26 Dec): disk count 0 while the run had delivered 138 of 604, so the card said
        // «المصحف ناقص 604 صفحة من 604» over «بيتحمّل 138 من 604». Mid-run the title names no gap at all.
        val card = MushafPackLogic.verifiedCard(0, true)
        val heading = MushafPackLogic.cardHeading(card, MushafPackLogic.RunProgress(done = 138, total = 604))
        assertEquals(MushafPackLogic.CardHeading.InFlight, heading)
    }

    @Test fun aStoppedRunNamesTheGapFromDisk() {
        val card = MushafPackLogic.verifiedCard(138, false)
        val heading = MushafPackLogic.cardHeading(card, null)
        assertTrue(heading is MushafPackLogic.CardHeading.Gap)
        heading as MushafPackLogic.CardHeading.Gap
        assertEquals(466, heading.missing)
        assertEquals(604, heading.total)
    }

    @Test fun completeAndUnknownHeadingsAreNotGaps() {
        assertEquals(
            MushafPackLogic.CardHeading.Complete,
            MushafPackLogic.cardHeading(MushafPackLogic.verifiedCard(604, false), null),
        )
        assertEquals(
            MushafPackLogic.CardHeading.Unknown,
            MushafPackLogic.cardHeading(MushafPackLogic.verifiedCard(null, false), null),
        )
    }

    @Test fun outOfRangeValidationIsClamped() {
        assertEquals(604, MushafPackLogic.verifiedCard(999, false).cachedPages)
        assertEquals(0, MushafPackLogic.verifiedCard(-1, false).cachedPages)
    }
}
