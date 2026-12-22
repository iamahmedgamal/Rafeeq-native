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
    fun oneGoodFrameIsNotEnoughAndAStreakThatHoldsIs() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val frame = DawnTestScenes.rotate(placeA, 4f)
        // Three frames a tenth of a second apart is not proof of anything (22 Dec review, P2): the streak has to
        // hold for CONSECUTIVE_HOLD_MS of real time as well.
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(frame, 100L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(frame, 200L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(frame, 300L))
        // Same frame, now held past the window.
        assertEquals(DawnOutcome.MATCH, verification.onFrame(frame, 100L + DawnThresholds.CONSECUTIVE_HOLD_MS))
    }

    @Test
    fun aLuckyFrameInTheMiddleOfABadStreakDoesNotCount() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val good = DawnTestScenes.rotate(placeA, 4f)
        assertEquals(DawnOutcome.NO_MATCH, verification.onFrame(placeB, 0L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, 100L))
        assertEquals(DawnOutcome.NO_MATCH, verification.onFrame(placeB, 200L))
        // The streak restarted: one good frame after a NO_MATCH is not two.
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, 300L))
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
    fun unusableFramesAreMeasuredInTimeNotInFrames() {
        // A lens covered for two seconds used to be enough: 40 frames at 30 fps is 1.3 s, and the attempt ended
        // without ever seeing the room (22 Dec review, P1). Now the window is a duration.
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val flat = DawnTestScenes.flatWall()
        var t = 0L
        while (t < 2_000L) {
            assertEquals("still asking at ${t}ms", DawnOutcome.UNCLEAR, verification.onFrame(flat, t))
            t += 33L // 30 fps
        }
        // And it does end: past the window the attempt is over, not asking forever.
        assertEquals(
            DawnOutcome.EMERGENCY,
            verification.onFrame(flat, DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP),
        )
    }

    @Test
    fun anUncoveredLensResetsTheUnusableClock() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val flat = DawnTestScenes.flatWall()
        val good = DawnTestScenes.rotate(placeA, 4f)
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(flat, 0L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(flat, 3_000L))
        // The person uncovers the lens and the good frame resets the clock.
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, 4_000L))
        assertEquals(
            DawnOutcome.UNCLEAR,
            verification.onFrame(flat, 4_100L),
        )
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
    fun aMissingCameraOrAPersonAskingForHelpEndsTheAttemptWithoutProvingAnything() {
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        assertEquals(DawnOutcome.EMERGENCY, verification.cameraUnavailable())
        assertEquals(DawnOutcome.EMERGENCY, verification.userAskedForHelp())
        // The P0 of the 22 Dec review: none of these may be read as "the person got up".
        assertTrue(!verification.cameraUnavailable().provesDawn)
        assertTrue(!verification.userAskedForHelp().provesDawn)
    }

    @Test
    fun onlyMatchProvesTheDawn() {
        // The property the proof screen has to read. Every way of not matching - including every way of the
        // check failing - is "not verified", never a granted proof.
        assertTrue(DawnOutcome.MATCH.provesDawn)
        for (other in listOf(DawnOutcome.NO_MATCH, DawnOutcome.UNCLEAR, DawnOutcome.EMERGENCY)) {
            assertTrue("$other must not prove the dawn", !other.provesDawn)
        }
    }

    @Test
    fun aRetryStartsFromZero() {
        // The screen's «جرّب تاني» reuses the same instance. It used to inherit the first attempt's deadline, streak
        // and unusable clock (22 Dec review, P1), so a retry after the deadline ended immediately.
        val verification = DawnVerification(listOf(refA), startedAtMs = 0L)
        val good = DawnTestScenes.rotate(placeA, 4f)
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, 100L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, 200L))
        assertEquals(DawnOutcome.EMERGENCY, verification.onFrame(good, DawnThresholds.GIVE_UP_AFTER_MS))

        val base = DawnThresholds.GIVE_UP_AFTER_MS
        verification.restart(base)
        assertEquals("a fresh attempt counts its frames again", 0, verification.framesSeen)
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, base + 100L))
        assertEquals(DawnOutcome.UNCLEAR, verification.onFrame(good, base + 600L))
        assertEquals(
            DawnOutcome.MATCH,
            verification.onFrame(good, base + 100L + DawnThresholds.CONSECUTIVE_HOLD_MS),
        )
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
