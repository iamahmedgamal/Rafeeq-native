package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two numbers that decide a morning, and the geometry that feeds them.
 *
 * The thresholds are main's measurement on the shipping file (33 rugs, 38 basins, 70 negatives): a rug passes at
 * 0.30, a basin at 0.25. They are asserted at the boundary because a threshold that drifts by 0.01 is a change to who
 * gets let through at 5am, and nobody would notice it in a diff.
 */
class DawnClassifierTest {

    @Test fun theRugThresholdIsInclusiveAtThirtyPercent() {
        assertTrue(DawnVerdictRule.decide(rug = 0.30f, basin = 0f) is DawnVerdict.Confident)
        assertTrue(DawnVerdictRule.decide(rug = 0.29f, basin = 0f) is DawnVerdict.Unsure)
    }

    @Test fun theBasinThresholdIsInclusiveAtTwentyFivePercent() {
        assertTrue(DawnVerdictRule.decide(rug = 0f, basin = 0.25f) is DawnVerdict.Confident)
        assertTrue(DawnVerdictRule.decide(rug = 0f, basin = 0.24f) is DawnVerdict.Unsure)
    }

    /** A basin sits at 0.26 and a rug at 0.31: the rug is the stronger reading and the log says so. */
    @Test fun whenBothPassTheStrongerOneWins() {
        val verdict = DawnVerdictRule.decide(rug = 0.31f, basin = 0.26f) as DawnVerdict.Confident
        assertEquals(DawnSubject.RUG, verdict.subject)
        assertEquals(0.31f, verdict.probability, 0.0001f)

        val basin = DawnVerdictRule.decide(rug = 0.30f, basin = 0.55f) as DawnVerdict.Confident
        assertEquals(DawnSubject.BASIN, basin.subject)
    }

    /** Nothing over the line: the alarm keeps ringing. The two numbers are kept so the screen can say «قرّب». */
    @Test fun neitherOverTheLineIsUnsureAndKeepsBothNumbers() {
        val verdict = DawnVerdictRule.decide(rug = 0.12f, basin = 0.07f) as DawnVerdict.Unsure
        assertEquals(0.12f, verdict.rug, 0.0001f)
        assertEquals(0.07f, verdict.basin, 0.0001f)
    }

    /** Two passes, best wins: the crop sees a rug that fills the frame, the letterbox sees the one that does not. */
    @Test fun theBetterOfTwoPassesIsTheOneKept() {
        assertEquals(0.44f, DawnVerdictRule.best(0.44f, 0.12f), 0.0001f)
        assertEquals(0.44f, DawnVerdictRule.best(0.12f, 0.44f), 0.0001f)
        assertEquals(0f, DawnVerdictRule.best(0f, 0f), 0.0001f)
    }

    @Test fun theCropTakesTheSquareInTheMiddle() {
        assertEquals(DawnPreprocess.Box(left = 50, top = 0, width = 300, height = 300), DawnPreprocess.centerCrop(400, 300))
        assertEquals(DawnPreprocess.Box(left = 0, top = 50, width = 300, height = 300), DawnPreprocess.centerCrop(300, 400))
        assertEquals(DawnPreprocess.Box(left = 0, top = 0, width = 224, height = 224), DawnPreprocess.centerCrop(224, 224))
    }

    /** The whole frame, proportions kept, centred on a black 224 square: 400x300 lands at y=28 with height 168. */
    @Test fun theLetterboxKeepsTheFrameWholeAndCentred() {
        assertEquals(
            DawnPreprocess.Box(left = 0, top = 28, width = 224, height = 168),
            DawnPreprocess.letterbox(400, 300, 224),
        )
        assertEquals(
            DawnPreprocess.Box(left = 28, top = 0, width = 168, height = 224),
            DawnPreprocess.letterbox(300, 400, 224),
        )
    }

    /** A zero-sized frame cannot divide by zero on a broken camera; it degrades to the whole canvas. */
    @Test fun aBrokenFrameSizeStillGivesAUsableBox() {
        assertEquals(DawnPreprocess.Box(0, 0, 224, 224), DawnPreprocess.letterbox(0, 0, 224))
        assertEquals(DawnPreprocess.Box(0, 0, 1, 1), DawnPreprocess.centerCrop(0, 0))
    }

    /** The light gate reads this number, and the floor is 40: black is 0, white is 255, pure red is 85. */
    @Test fun brightnessIsTheMeanOfTheThreeChannels() {
        assertEquals(0f, DawnPreprocess.meanBrightness(intArrayOf(0xFF000000.toInt())), 0.001f)
        assertEquals(255f, DawnPreprocess.meanBrightness(intArrayOf(0xFFFFFFFF.toInt())), 0.001f)
        assertEquals(85f, DawnPreprocess.meanBrightness(intArrayOf(0xFFFF0000.toInt())), 0.001f)
        assertEquals(0f, DawnPreprocess.meanBrightness(IntArray(0)), 0.001f)
        assertEquals(
            "half black and half white is 127.5",
            127.5f,
            DawnPreprocess.meanBrightness(intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())),
            0.001f,
        )
    }
}
