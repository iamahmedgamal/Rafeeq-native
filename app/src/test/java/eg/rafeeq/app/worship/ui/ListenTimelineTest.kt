package eg.rafeeq.app.worship.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListenTimelineTest {
    @Test fun recordedSurahPublishesKnownDurationAndPosition() {
        val t = ListenTimeline.of(false, 240_000L, 60_000L, true)
        assertEquals(240_000L, t.durationMs)
        assertEquals(60_000L, t.positionMs)
        assertTrue(t.canSeek)
        assertEquals(90_000L, t.seekTarget(90_000L))
    }

    @Test fun radioNeverPublishesAProgressBarEvenIfPlayerReportsDuration() {
        val t = ListenTimeline.of(true, 240_000L, 60_000L, true)
        assertNull(t.durationMs)
        assertNull(t.positionMs)
        assertFalse(t.canSeek)
        assertNull(t.seekTarget(90_000L))
    }

    @Test fun unknownDurationAndNonSeekableTracksNeverAdvertiseSeek() {
        val unknown = ListenTimeline.of(false, -1L, 100L, true)
        assertNull(unknown.durationMs)
        assertNull(unknown.positionMs)
        assertFalse(unknown.canSeek)
        val finite = ListenTimeline.of(false, 300L, 100L, false)
        assertEquals(300L, finite.durationMs)
        assertEquals(100L, finite.positionMs)
        assertFalse(finite.canSeek)
        assertNull(finite.seekTarget(100L))
    }

    @Test fun playerPositionAndRequestedSeekAreClampedToTheRealDuration() {
        val t = ListenTimeline.of(false, 300L, 400L, true)
        assertEquals(300L, t.positionMs)
        assertEquals(0L, t.seekTarget(-10L))
        assertEquals(300L, t.seekTarget(500L))
    }
}
