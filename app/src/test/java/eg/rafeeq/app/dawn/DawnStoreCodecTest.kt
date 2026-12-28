package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The morning log: what a week of Fajr mornings looks like on disk.
 *
 * The old design stored a reference photo's fingerprint here, and these tests guarded that round-trip. The ladder
 * replaced the reference entirely (Ahmed, 28 Dec 2026), so what is left to guard is the log itself - and the one rule
 * that matters inside a ringing alarm: a damaged string is an empty log, never an exception.
 */
class DawnStoreCodecTest {

    private fun morning(day: String, proved: Boolean, via: String) = DawnAttempt(
        day = day,
        proved = proved,
        via = via,
        atMs = 1_700_000_000_000L,
        ringingMs = 42_000L,
    )

    @Test fun aWeekOfMorningsSurvivesTheRoundTrip() {
        val log = listOf(
            morning("2026-12-24", proved = true, via = DawnAttempt.VIA_PHOTO),
            morning("2026-12-25", proved = true, via = DawnAttempt.VIA_PUZZLE),
            morning("2026-12-26", proved = false, via = DawnAttempt.VIA_NONE),
        )
        val back = DawnCodec.decodeAttempts(DawnCodec.encodeAttempts(log))
        assertEquals(3, back.size)
        assertEquals(log, back)
    }

    /** A puzzle morning is a verified morning. The log keeps the route for the record, never as a lesser mark. */
    @Test fun thePuzzleRouteIsRecordedWithoutDowngradingTheMorning() {
        val back = DawnCodec.decodeAttempts(
            DawnCodec.encodeAttempts(listOf(morning("2026-12-25", proved = true, via = DawnAttempt.VIA_PUZZLE))),
        )
        assertEquals(DawnAttempt.VIA_PUZZLE, back[0].via)
        assertTrue("the morning is verified exactly like a photo morning", back[0].proved)
    }

    @Test fun aDamagedLogIsAnEmptyLogAndNeverAThrow() {
        assertEquals(emptyList<DawnAttempt>(), DawnCodec.decodeAttempts(null))
        assertEquals(emptyList<DawnAttempt>(), DawnCodec.decodeAttempts(""))
        assertEquals(emptyList<DawnAttempt>(), DawnCodec.decodeAttempts("not json at all"))
        assertEquals(emptyList<DawnAttempt>(), DawnCodec.decodeAttempts("""[{"day":"2026-12-25"}]"""))
    }

    /** An entry written before `via` existed still reads, as `none`, instead of disappearing from the log. */
    @Test fun anOlderEntryWithoutTheRouteStillReads() {
        val legacy = """[{"day":"2026-12-20","proved":true,"at":1700000000000,"ring":1000}]"""
        val back = DawnCodec.decodeAttempts(legacy)
        assertEquals(1, back.size)
        assertEquals(DawnAttempt.VIA_NONE, back[0].via)
        assertTrue(back[0].proved)
    }

    @Test fun theLogKeepsTheNewestMonthOnly() {
        val many = (1..40).map { morning("day-$it", proved = it % 2 == 0, via = DawnAttempt.VIA_PHOTO) }
        val back = DawnCodec.decodeAttempts(DawnCodec.encodeAttempts(many))
        assertEquals(DawnCodec.MAX_ATTEMPTS, back.size)
        assertEquals("day-40", back.last().day)
        assertFalse(back.any { it.day == "day-1" })
    }
}
