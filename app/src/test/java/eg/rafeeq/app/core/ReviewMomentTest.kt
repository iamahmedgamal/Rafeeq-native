package eg.rafeeq.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewMomentTest {
    private val day = 24L * 60 * 60 * 1000
    private val installed = 1_000_000_000_000L

    @Test
    fun neverInTheFirstThreeDays() {
        assertFalse(ReviewMoment.eligible(installed + 2 * day, installed, 0L, 0))
        assertTrue(ReviewMoment.eligible(installed + 3 * day, installed, 0L, 0))
    }

    @Test
    fun onceEvery120Days() {
        val last = installed + 10 * day
        assertFalse(ReviewMoment.eligible(last + 119 * day, installed, last, 1))
        assertTrue(ReviewMoment.eligible(last + 120 * day, installed, last, 1))
    }

    @Test
    fun threeTimesAtMost() {
        assertFalse(ReviewMoment.eligible(installed + 1000 * day, installed, installed + 10 * day, 3))
    }
}
