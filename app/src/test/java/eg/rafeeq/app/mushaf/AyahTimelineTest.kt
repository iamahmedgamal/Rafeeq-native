package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The highlight rule, against the real timings of Al-Fatihah and the first
 * ayahs of Al-Baqarah (captured 2026-12-21).
 */
class AyahTimelineTest {

    private fun fatihah(): AyahTimeline {
        val api = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
        val spans = api.parseAyahTimings(Mp3QuranTestSupport.fixture("ayah-timings-1.json"))
        return requireNotNull(AyahTimeline.of(spans))
    }

    private fun baqarah(): AyahTimeline {
        val api = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
        val spans = api.parseAyahTimings(Mp3QuranTestSupport.fixture("ayah-timings-2.json"))
        return requireNotNull(AyahTimeline.of(spans))
    }

    @Test fun beforeTheFirstAyahNothingIsHighlighted() {
        assertNull(fatihah().highlightAt(0))
        assertNull(fatihah().ayahAt(0))
    }

    @Test fun theSoundingAyahIsTheOneWhoseSpanContainsThePosition() {
        val t = fatihah()
        assertEquals(1, t.ayahAt(6_409))
        assertEquals(1, t.ayahAt(7_000))
        assertEquals(2, t.ayahAt(12_361))
        assertEquals(7, t.ayahAt(53_939))
    }

    @Test fun theOneMillisecondGapBetweenAyahsKeepsTheLastHighlight() {
        val t = fatihah()
        // Ayah 1 ends at 12_360 (exclusive) and ayah 2 starts at 12_361.
        assertNull(t.ayahAt(12_360))
        assertEquals(1, t.highlightAt(12_360))
    }

    @Test fun afterTheLastAyahTheHighlightHoldsAndNothingSounds() {
        val t = fatihah()
        assertNull(t.ayahAt(53_940))
        assertEquals(7, t.highlightAt(53_940))
        assertNull(t.ayahAt(60_000))
        assertEquals(7, t.highlightAt(60_000))
    }

    @Test fun theBasmalahOfSurahTwoIsNeverHighlightedAsAnAyah() {
        val t = baqarah()
        // Ayah 0 is the basmalah: it sounds, but it is not an ayah of the surah.
        assertNull(t.ayahAt(3_000))
        assertNull(t.highlightAt(3_000))
        assertEquals(1, t.ayahAt(7_177))
    }

    @Test fun seekTargetsComeFromTheTimings() {
        val t = fatihah()
        assertEquals(39_750L, t.startOfAyah(7))
        assertNull(t.startOfAyah(9))
        assertEquals(39_750L, t.seekTargetForAyah(7))
        assertNull(t.seekTargetForAyah(9))
    }

    @Test fun nextAndPreviousFollowTheAyahListNotTheGaps() {
        val t = fatihah()
        assertEquals(2, t.nextAyahAfter(7_000))
        // In the gap between ayah 1 and 2 the highlight still holds ayah 1,
        // so "next" lands on 2 rather than jumping past it.
        assertEquals(2, t.nextAyahAfter(12_360))
        assertNull(t.nextAyahAfter(53_000))

        // Inside the first three seconds of an ayah, "previous" goes back one.
        assertEquals(6, t.previousAyahBefore(40_000))
        // Later in the same ayah, "previous" restarts it.
        assertEquals(7, t.previousAyahBefore(45_000))
        // On the first ayah it restarts, because there is nothing before it.
        assertEquals(1, t.previousAyahBefore(10_000))
    }

    @Test fun progressInsideAnAyahIsAFraction() {
        val t = fatihah()
        val mid = (6_409L + 12_360L) / 2
        assertEquals(0.5f, t.fractionInAyah(mid), 0.02f)
        assertEquals(0f, t.fractionInAyah(12_360), 0.0001f)
    }

    @Test fun aFileWithNoUsableTimingGetsNoTimeline() {
        assertNull(AyahTimeline.of(emptyList()))
        assertNull(AyahTimeline.of(listOf(Mp3QuranV4.AyahSpan(0, 0, 5_000))))
        assertNull(AyahTimeline.of(listOf(Mp3QuranV4.AyahSpan(1, 5_000, 5_000))))
        assertNotNull(AyahTimeline.of(listOf(Mp3QuranV4.AyahSpan(1, 0, 5_000))))
    }

    @Test fun entriesAreSortedEvenWhenThePayloadIsNot() {
        val t = requireNotNull(
            AyahTimeline.of(
                listOf(
                    Mp3QuranV4.AyahSpan(2, 5_000, 9_000),
                    Mp3QuranV4.AyahSpan(1, 1_000, 5_000)
                )
            )
        )
        assertEquals(listOf(1, 2), t.ayahs)
        assertEquals(1, t.ayahAt(2_000))
        assertTrue(t.endMs == 9_000L)
    }
}
