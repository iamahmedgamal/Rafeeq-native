package eg.rafeeq.app.community

import org.junit.Assert.*
import org.junit.Test

class FeedPresentationTest {
    @Test fun equalOrEarlierTimestampIsNotAnEdit() {
        assertFalse(FeedPresentation.meaningfulEdit(100.0, 100.0))
        assertFalse(FeedPresentation.meaningfulEdit(100.0, 99.0))
        assertFalse(FeedPresentation.meaningfulEdit(100.0, 0.0))
        assertFalse(FeedPresentation.meaningfulEdit(100.0, Double.NaN))
        assertFalse(FeedPresentation.meaningfulEdit(100.0, Double.POSITIVE_INFINITY))
    }
    @Test fun pressFeedbackIsBoundedAndDisabledByQuietMode() {
        assertEquals(0.92f, FeedPresentation.pressScale(true, true, false), 0f)
        assertEquals(1f, FeedPresentation.pressScale(false, true, false), 0f)
        assertEquals(1f, FeedPresentation.pressScale(true, false, false), 0f)
        assertEquals(1f, FeedPresentation.pressScale(true, true, true), 0f)
    }
    @Test fun onlyWarningAndFeeUpdatesUseCautionAccent() {
        assertTrue(FeedPresentation.isCautionTag("warning"))
        assertTrue(FeedPresentation.isCautionTag("fee_update"))
        assertFalse(FeedPresentation.isCautionTag("question"))
        assertFalse(FeedPresentation.isCautionTag("experience"))
    }

    @Test fun actualEditRemainsVisibleWhenCreationMissingOrOlder() {
        assertTrue(FeedPresentation.meaningfulEdit(100.0, 101.0))
        assertTrue(FeedPresentation.meaningfulEdit(Double.NaN, 101.0))
        assertTrue(FeedPresentation.meaningfulEdit(0.0, 101.0))
    }
}
