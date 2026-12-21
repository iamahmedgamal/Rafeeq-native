package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The dawn check, proven without a phone.
 *
 * The rule these tests defend: a frame that is not clearly the registered place
 * never returns MATCH, and no path leaves the alarm ringing forever — an unclear
 * frame asks again, and the attempt always ends by opening the alarm.
 */
class DawnMatcherTest {

    private val placeA = DawnTestScenes.placeA()
    private val placeB = DawnTestScenes.placeB()
    private val placeC = DawnTestScenes.placeC()
    private val refA = DawnDescriptors.describe(placeA)

    // ---------------------------------------------------------------- accept

    @Test
    fun samePlaceFromThreeAnglesAndDifferentLightingIsAccepted() {
        // Three angles, two exposures and a step to the side: what the registration
        // flow itself asks for, and what the alarm must accept in the morning.
        val angles = listOf(
            DawnTestScenes.rotate(placeA, 8f),
            DawnTestScenes.rotate(placeA, -6f),
            DawnTestScenes.brightness(DawnTestScenes.translate(placeA, 14, -10), 0.65f),
        )
        for ((i, frame) in angles.withIndex()) {
            val score = DawnMatcher.matchScore(refA, DawnDescriptors.describe(frame))
            val quality = DawnQualityMeter.measure(frame)
            assertEquals("angle ${i + 1} scored $score", DawnOutcome.MATCH, DawnJudge.judge(score, quality))
        }
    }

    @Test
    fun oneGoodFrameIsNotEnoughAndThreeInARowAre() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val frame = DawnTestScenes.rotate(placeA, 4f)
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(frame, 100L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(frame, 200L))
        assertEquals(DawnOutcome.MATCH, verification.onFrame(frame, 300L))
    }

    @Test
    fun blurAndNoiseStillCountAsTheSamePlace() {
        for (frame in listOf(
            DawnTestScenes.blur(placeA, 4),
            DawnTestScenes.noise(placeA, 12f, 3),
            DawnTestScenes.noise(DawnTestScenes.brightness(placeA, 0.8f), 8f, 5),
        )) {
            val score = DawnMatcher.matchScore(refA, DawnDescriptors.describe(frame))
            val quality = DawnQualityMeter.measure(frame)
            assertEquals("scored $score", DawnOutcome.MATCH, DawnJudge.judge(score, quality))
        }
    }

    // ---------------------------------------------------------------- reject

    @Test
    fun anotherPlaceIsRejected() {
        for (other in listOf(placeB, placeC, DawnTestScenes.brightness(placeB, 0.8f), DawnTestScenes.rotate(placeB, 7f))) {
            val score = DawnMatcher.matchScore(refA, DawnDescriptors.describe(other))
            val quality = DawnQualityMeter.measure(other)
            assertTrue("a different room scored $score", score < DawnThresholds.NO_MATCH_BELOW)
            assertEquals(DawnOutcome.NO_MATCH, DawnJudge.judge(score, quality))
        }
    }

    @Test
    fun aDifferentPlaceNeverReachesMatchThroughTheStreak() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val frame = placeB
        var last = DawnOutcome.UNCLEAR
        for (i in 0 until 30) last = verification.onFrame(frame, i * 100L)
        assertEquals(DawnOutcome.NO_MATCH, last)
    }

    // ---------------------------------------------------------------- unclear

    @Test
    fun aFlatWallIsUnclearAndNeverAVerdict() {
        val flat = DawnTestScenes.flatWall()
        val score = DawnMatcher.matchScore(refA, DawnDescriptors.describe(flat))
        val quality = DawnQualityMeter.measure(flat)
        assertTrue("a flat wall must not be usable", !quality.usable)
        // The score may say anything at all; a frame with nothing in it is never a verdict.
        assertEquals(DawnOutcome.UNCLEAR, DawnJudge.judge(score, quality))
    }

    @Test
    fun aDarkFrameAsksForLightInsteadOfLockingThePersonOut() {
        val dark = DawnTestScenes.brightness(placeA, 0.06f)
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(dark, 0L))
    }

    // ---------------------------------------------------------------- fail open

    @Test
    fun tooManyUnusableFramesOpenTheAlarm() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val flat = DawnTestScenes.flatWall()
        var last = DawnOutcome.UNCLEAR
        for (i in 0 until DawnThresholds.UNUSABLE_FRAMES_BEFORE_GIVING_UP) {
            last = verification.onFrame(flat, i * 50L)
        }
        assertEquals(DawnOutcome.EMERGENCY, last)
    }

    @Test
    fun theAttemptAlwaysEndsByOpeningTheAlarm() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        assertEquals(
            DawnOutcome.EMERGENCY,
            verification.onFrame(placeB, DawnThresholds.GIVE_UP_AFTER_MS),
        )
    }

    @Test
    fun aMissingCameraOrAPersonAskingForHelpOpensTheAlarm() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        assertEquals(DawnOutcome.EMERGENCY, verification.cameraUnavailable())
        assertEquals(DawnOutcome.EMERGENCY, verification.userAskedForHelp())
    }

    // ---------------------------------------------------------------- calibration guard

    @Test
    fun theThresholdStaysInsideTheMeasuredGap() {
        val same = listOf(
            placeA,
            DawnTestScenes.brightness(placeA, 0.65f),
            DawnTestScenes.brightness(placeA, 1.30f),
            DawnTestScenes.rotate(placeA, 8f),
            DawnTestScenes.rotate(placeA, -6f),
            DawnTestScenes.translate(placeA, 14, -10),
            DawnTestScenes.blur(placeA, 2),
            DawnTestScenes.blur(placeA, 4),
            DawnTestScenes.noise(placeA, 12f, 3),
        ).map { DawnMatcher.matchScore(refA, DawnDescriptors.describe(it)) }

        val other = listOf(placeB, placeC, DawnTestScenes.brightness(placeB, 0.8f), DawnTestScenes.rotate(placeB, 7f))
            .map { DawnMatcher.matchScore(refA, DawnDescriptors.describe(it)) }

        val worstSame = same.min()
        val bestOther = other.max()
        assertTrue("worst same-place frame scored $worstSame", worstSame > DawnThresholds.MATCH_AT)
        assertTrue("best different-place frame scored $bestOther", bestOther < DawnThresholds.NO_MATCH_BELOW)
        assertTrue("no grey band between $bestOther and $worstSame", DawnThresholds.NO_MATCH_BELOW <= DawnThresholds.MATCH_AT)
    }

    @Test
    fun everyPartOfTheScoreIsInRange() {
        val parts = DawnMatcher.parts(refA, DawnDescriptors.describe(DawnTestScenes.rotate(placeA, 5f)))
        assertTrue(parts.histogram in 0f..1f)
        assertTrue(parts.edges in 0f..1f)
        assertTrue(parts.hash in 0f..1f)
    }
}
