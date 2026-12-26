package eg.rafeeq.app.mushaf

import org.junit.Assert.*
import org.junit.Test

class PageDecodeResultTest {
    @Test fun pendingHoldsPreviousPage() {
        val result = PageDecodeResult<Int>(null, false)
        assertFalse(result.failed)
        assertEquals(569, result.visibleWhilePending(569))
    }
    @Test fun failureNeverLabelsPreviousPageAsMissingTarget() {
        val result = PageDecodeResult<Int>(null, true)
        assertTrue(result.failed)
        assertNull(result.visibleWhilePending(569))
        assertNull(result.visibleWhilePending(null))
    }
    @Test fun svgReadFailureAndRetryAreDistinctFromPending() {
        assertFalse(PageDecodeResult<String>(null, false).failed)
        assertTrue(PageDecodeResult<String>(null, true).failed)
        assertEquals("<svg/>", PageDecodeResult("<svg/>", true).value)
    }
    @Test fun successfulRetryDisplaysCurrentPage() {
        val result = PageDecodeResult(570, true)
        assertFalse(result.failed)
        assertEquals(570, result.visibleWhilePending(569))
    }
}
