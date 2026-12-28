package eg.rafeeq.app.dawn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The Fajr ladder's rules, each test named for the morning it protects.
 *
 * Ahmed's spec (via main, 28 Dec 2026, 15:43) is short enough to hold in the head, and every line of it was a real
 * decision - so every line gets a test that fails if the line is quietly dropped:
 *
 *  - five photo attempts, and a dark frame is not one of them;
 *  - then a maths puzzle on a number keypad, with the camera still available;
 *  - three correct in a row stops the alarm and the day counts as verified;
 *  - three wrong answers, or five minutes, stops it and records «مش متحقق»;
 *  - and a puzzle morning carries the same mark as a photo morning, because Ahmed said so in those words.
 */
class DawnLadderTest {

    private var clock = 1_000_000L

    private fun ladder() = DawnLadder(nowMs = { clock })

    private fun rejected(n: Int, ladder: DawnLadder) {
        repeat(n) { ladder.onPhoto(brightness = 128f, confident = false) }
    }

    private fun correct(n: Int, ladder: DawnLadder) {
        repeat(n) { ladder.onAnswer(true) }
    }

    /**
     * The dark is the case that would break the ladder in practice: in main's measurement the washbasin reads 39%
     * at 30/255 brightness, so five attempts spent in a dark room would send a person to the puzzle for nothing.
     */
    @Test fun aDarkFrameIsNotAnAttempt() {
        val ladder = ladder()
        repeat(10) { ladder.onPhoto(brightness = 12f, confident = false) }
        assertEquals("a dark frame must not spend one of the five", 0, ladder.attempts)
        assertEquals(5, ladder.attemptsLeft)
        assertEquals(DawnLadder.Phase.PHOTO, ladder.phase)
        assertEquals("and the count is kept, so the screen can say why", 10, ladder.darkShots)
    }

    /** The floor is «< 40», so 40 itself is a frame the model is allowed to judge. */
    @Test fun theFloorIsStrictlyBelowForty() {
        val below = ladder()
        below.onPhoto(brightness = 39.9f, confident = false)
        assertEquals(0, below.attempts)

        val at = ladder()
        at.onPhoto(brightness = 40f, confident = false)
        assertEquals(1, at.attempts)
    }

    @Test fun fiveRefusedFramesOpenThePuzzle() {
        val ladder = ladder()
        rejected(4, ladder)
        assertEquals("four is not enough", DawnLadder.Phase.PHOTO, ladder.phase)
        assertEquals(1, ladder.attemptsLeft)
        rejected(1, ladder)
        assertEquals(DawnLadder.Phase.PUZZLE, ladder.phase)
        assertEquals(0, ladder.attemptsLeft)
    }

    @Test fun aGoodFrameVerifiesBeforeTheAttemptsRunOut() {
        val ladder = ladder()
        rejected(3, ladder)
        val result = ladder.onPhoto(brightness = 128f, confident = true)
        assertEquals(DawnLadder.PhotoResult.Verified, result)
        assertEquals(DawnLadder.Phase.VERIFIED, ladder.phase)
        assertEquals("the counter stops where it stopped", 3, ladder.attempts)
    }

    @Test fun threeCorrectAnswersInARowStopTheAlarm() {
        val ladder = ladder()
        rejected(5, ladder)
        assertEquals(DawnLadder.AnswerResult.Recorded(correctRun = 1, wrongLeft = 3), ladder.onAnswer(true))
        assertEquals(DawnLadder.AnswerResult.Recorded(correctRun = 2, wrongLeft = 3), ladder.onAnswer(true))
        assertEquals(DawnLadder.AnswerResult.Verified, ladder.onAnswer(true))
        assertEquals(DawnLadder.Phase.VERIFIED, ladder.phase)
    }

    /** «ورا بعض» is the spec's word: a wrong answer starts the run again, it does not pause it. */
    @Test fun aWrongAnswerBreaksTheRunWithoutEndingIt() {
        val ladder = ladder()
        rejected(5, ladder)
        correct(2, ladder)
        assertEquals(DawnLadder.AnswerResult.Recorded(correctRun = 0, wrongLeft = 2), ladder.onAnswer(false))
        correct(2, ladder)
        assertEquals("two after a wrong answer is still not three", DawnLadder.Phase.PUZZLE, ladder.phase)
        assertEquals(DawnLadder.AnswerResult.Verified, ladder.onAnswer(true))
    }

    @Test fun threeWrongAnswersEndIt() {
        val ladder = ladder()
        rejected(5, ladder)
        ladder.onAnswer(false)
        ladder.onAnswer(false)
        assertEquals(DawnLadder.AnswerResult.NotVerified, ladder.onAnswer(false))
        assertEquals(DawnLadder.Phase.NOT_VERIFIED, ladder.phase)
    }

    @Test fun fiveMinutesEndIt() {
        val ladder = ladder()
        rejected(5, ladder)
        clock += DawnLadder.PUZZLE_WINDOW_MS - 1
        assertFalse("one millisecond short is still the puzzle", ladder.onTick())
        assertEquals(DawnLadder.Phase.PUZZLE, ladder.phase)
        clock += 1
        assertTrue(ladder.onTick())
        assertEquals(DawnLadder.Phase.NOT_VERIFIED, ladder.phase)
    }

    /** «الكاميرا تفضل متاحة» (Ahmed, 15:43): a photo that lands while the puzzle is up still proves the morning. */
    @Test fun aPhotoStillVerifiesDuringThePuzzle() {
        val ladder = ladder()
        rejected(5, ladder)
        assertEquals(DawnLadder.Phase.PUZZLE, ladder.phase)
        assertEquals(DawnLadder.PhotoResult.Verified, ladder.onPhoto(brightness = 128f, confident = true))
        assertEquals(DawnLadder.Phase.VERIFIED, ladder.phase)
    }

    /** And a refused frame during the puzzle costs nothing either: the five are spent, the puzzle is the way on. */
    @Test fun aRefusedFrameDuringThePuzzleIsNotASixthAttempt() {
        val ladder = ladder()
        rejected(5, ladder)
        ladder.onPhoto(brightness = 128f, confident = false)
        assertEquals(5, ladder.attempts)
        assertEquals(DawnLadder.Phase.PUZZLE, ladder.phase)
    }

    /**
     * Ahmed, 15:43: «لو وصل لمرحلة المسألة يبقى متحقق» - so the ladder has ONE verified state. If a later change
     * adds a "passed by puzzle" flag, this test is where it has to argue with him.
     */
    @Test fun aPuzzleMorningCarriesTheSameMarkAsAPhotoMorning() {
        val byPhoto = ladder()
        byPhoto.onPhoto(brightness = 128f, confident = true)

        val byPuzzle = ladder()
        rejected(5, byPuzzle)
        correct(3, byPuzzle)

        assertEquals(DawnLadder.Phase.VERIFIED, byPhoto.phase)
        assertEquals(DawnLadder.Phase.VERIFIED, byPuzzle.phase)
        assertEquals("no extra mark distinguishes the two mornings", byPhoto.phase, byPuzzle.phase)
        // One verified state, and the negative one is not it. The first version of this line counted NOT_VERIFIED as
        // a second verified state because its name contains the word (build-check #1318).
        assertEquals(
            "the ladder must carry exactly one verified state",
            1,
            DawnLadder.Phase.entries.count { it.name.contains("VERIFIED") && !it.name.startsWith("NOT_") },
        )
    }

    @Test fun nothingChangesOnceTheLadderIsDecided() {
        val ladder = ladder()
        rejected(5, ladder)
        correct(3, ladder)
        assertEquals(DawnLadder.Phase.VERIFIED, ladder.phase)
        assertEquals(DawnLadder.PhotoResult.Ignored, ladder.onPhoto(brightness = 128f, confident = false))
        assertEquals(DawnLadder.AnswerResult.Ignored, ladder.onAnswer(false))
        assertFalse(ladder.onTick())
        assertEquals(DawnLadder.Phase.VERIFIED, ladder.phase)
        assertEquals("a decided ladder takes no more mistakes", 0, ladder.wrongAnswers)
    }

    @Test fun thePuzzleIsAlwaysSolvableAndNeverNegative() {
        val random = Random(7)
        repeat(500) {
            val problem = DawnPuzzle.next(random)
            assertTrue("answer went negative: $problem", problem.answer >= 0)
            assertTrue("two digits each: $problem", problem.left in 10..99 && problem.right in 10..99)
            assertTrue(DawnPuzzle.accepts(problem, problem.answer.toString()))
            assertTrue(DawnPuzzle.accepts(problem, " ${problem.answer} "))
        }
    }

    @Test fun theKeypadOnlyPassesTheRightNumber() {
        val problem = DawnPuzzle.Problem(left = 34, op = '+', right = 27)
        assertEquals(61, problem.answer)
        assertFalse(DawnPuzzle.accepts(problem, "60"))
        assertFalse(DawnPuzzle.accepts(problem, "6l"))
        assertFalse(DawnPuzzle.accepts(problem, ""))
        assertNotEquals(0, problem.answer)
    }
}
