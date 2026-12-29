package eg.rafeeq.app.dawn

/**
 * The Fajr ladder, as a state machine with no Android and no clock of its own.
 *
 * Ahmed's spec (via main, 28 Dec 2026, 15:43) replaced the old «دوس مستمر ١٥ ثانية» escape with two ways out, in
 * order:
 *
 *  1. A photo of a prayer rug or a washbasin. Five counted attempts, a visible counter, and verification decided
 *     off-device-free: the classifier answers [onPhoto] and this class only decides what that answer costs.
 *  2. After five attempts, a maths puzzle on a number keypad. Three correct answers in a row stop the alarm and
 *     the day counts as verified; three wrong answers, or five minutes, stop it and record «مش متحقق». The camera
 *     stays available while the puzzle is up, because a photo is still the better proof if one lands.
 *
 * Two things this class exists to get right, because both were real failures waiting to happen:
 *
 *  - **A dark frame costs nothing.** In the dark the washbasin drops to 39% (main's measurement, 28 Dec) and the
 *    person would burn all five attempts on shots the model cannot read. A frame below [BRIGHTNESS_FLOOR] is
 *    refused before it is counted, and the screen says «ولّع النور».
 *  - **Passing by the puzzle is passing.** Ahmed, 15:43: «لو وصل لمرحلة المسألة يبقى متحقق» - so there is one
 *    verified state, not two, and nothing downstream can mark a puzzle morning differently from a photo morning.
 *
 * The class never asks for a network and never waits on one: whatever produces the confidence has already done its
 * work by the time [onPhoto] is called. The clock is injected so the five-minute window is a test, not a phone.
 */
class DawnLadder(private val nowMs: () -> Long = { System.currentTimeMillis() }) {

    enum class Phase { PHOTO, PUZZLE, VERIFIED, NOT_VERIFIED }

    /** What one frame did to the ladder. The screen turns these into words; the words are not decided here. */
    sealed interface PhotoResult {
        /** Below [BRIGHTNESS_FLOOR]: not an attempt. The person is told to turn a light on. */
        data object TooDark : PhotoResult
        /** Counted and refused. [attemptsLeft] is what the visible counter shows. */
        data class Rejected(val attemptsLeft: Int) : PhotoResult
        /** The fifth attempt is spent, so the puzzle is up. */
        data object Puzzle : PhotoResult
        data object Verified : PhotoResult
        /** Nothing changed: the ladder is already decided. */
        data object Ignored : PhotoResult
    }

    sealed interface AnswerResult {
        /** Recorded; [correctRun] is the run of correct answers so far, [wrongLeft] the mistakes left. */
        data class Recorded(val correctRun: Int, val wrongLeft: Int) : AnswerResult
        data object Verified : AnswerResult
        data object NotVerified : AnswerResult
        data object Ignored : AnswerResult
    }

    var phase: Phase = Phase.PHOTO
        private set

    /** Counted photo attempts. A dark frame is not one of them. */
    var attempts: Int = 0
        private set

    /** Dark frames seen, kept for the log and for the message the screen shows. Not an attempt. */
    var darkShots: Int = 0
        private set

    /** Correct answers since the last wrong one: the spec's «٣ صح ورا بعض». */
    var correctRun: Int = 0
        private set

    /** Wrong answers in total. Three is the end. */
    var wrongAnswers: Int = 0
        private set

    private var puzzleOpenedAtMs: Long = 0L

    val attemptsLeft: Int get() = (PHOTO_ATTEMPTS - attempts).coerceAtLeast(0)
    val wrongLeft: Int get() = (PUZZLE_WRONG_LIMIT - wrongAnswers).coerceAtLeast(0)
    val decided: Boolean get() = phase == Phase.VERIFIED || phase == Phase.NOT_VERIFIED

    /** What is left of the five minutes while the puzzle is up; zero at any other time. */
    val puzzleRemainingMs: Long
        get() = if (phase != Phase.PUZZLE) 0L
        else (PUZZLE_WINDOW_MS - (nowMs() - puzzleOpenedAtMs)).coerceAtLeast(0L)

    /**
     * One frame came back from the camera. [brightness] is the mean 0..255 the capture measured; [confident] is
     * whatever the classifier concluded. The order matters: the light gate comes first, so a dark frame can never
     * spend an attempt, and a confident frame always wins - during the puzzle too.
     */
    fun onPhoto(brightness: Float, confident: Boolean): PhotoResult {
        if (decided) return PhotoResult.Ignored
        if (brightness < BRIGHTNESS_FLOOR) {
            darkShots++
            return PhotoResult.TooDark
        }
        if (confident) {
            phase = Phase.VERIFIED
            return PhotoResult.Verified
        }
        // The camera stays available while the puzzle is up (Ahmed, 15:43), so a refused frame there is not a
        // sixth attempt: the five are spent and the puzzle is the way on.
        if (phase == Phase.PUZZLE) return PhotoResult.Rejected(attemptsLeft = 0)
        attempts++
        if (attempts >= PHOTO_ATTEMPTS) {
            phase = Phase.PUZZLE
            puzzleOpenedAtMs = nowMs()
            return PhotoResult.Puzzle
        }
        return PhotoResult.Rejected(attemptsLeft = attemptsLeft)
    }

    /** One answer from the number keypad. */
    fun onAnswer(correct: Boolean): AnswerResult {
        if (phase != Phase.PUZZLE) return AnswerResult.Ignored
        if (correct) {
            correctRun++
            if (correctRun >= PUZZLE_CORRECT_RUN) {
                phase = Phase.VERIFIED
                return AnswerResult.Verified
            }
            return AnswerResult.Recorded(correctRun = correctRun, wrongLeft = wrongLeft)
        }
        // A wrong answer breaks the run («ورا بعض») and counts toward the three that end it.
        correctRun = 0
        wrongAnswers++
        if (wrongAnswers >= PUZZLE_WRONG_LIMIT) {
            phase = Phase.NOT_VERIFIED
            return AnswerResult.NotVerified
        }
        return AnswerResult.Recorded(correctRun = 0, wrongLeft = wrongLeft)
    }

    /**
     * Called while the puzzle is up. Returns true when the five minutes ran out, which stops the alarm and records
     * «مش متحقق». A phone whose clock jumps forward must not verify anybody, so only the puzzle window reads time.
     */
    fun onTick(): Boolean {
        if (phase != Phase.PUZZLE) return false
        if (nowMs() - puzzleOpenedAtMs < PUZZLE_WINDOW_MS) return false
        phase = Phase.NOT_VERIFIED
        return true
    }

    companion object {
        /** Five, from main's measurement: a waking person passes a photo 76% of the time, so five in a row fail
         *  0.08% - one morning in 1200. Three would send 4.1% of people to the puzzle in the dark; eight rings for
         *  another minute and a half for nothing. */
        const val PHOTO_ATTEMPTS = 5

        /** Mean brightness under 40/255 does not count as an attempt: in the dark the washbasin reads 39%. */
        const val BRIGHTNESS_FLOOR = 40f

        /** Three correct in a row, and the camera can stay up while they are given. */
        const val PUZZLE_CORRECT_RUN = 3

        /** Three wrong answers end it: the alarm stops and the day is «مش متحقق». */
        const val PUZZLE_WRONG_LIMIT = 3

        /** Five minutes on the puzzle is the end, so nobody sleeps through the whole window. */
        const val PUZZLE_WINDOW_MS = 5 * 60 * 1000L
    }
}

/**
 * The arithmetic the number keypad asks. Pure and seedable, so the puzzle is testable and a wrong answer is never a
 * matter of parsing.
 *
 * Addition and subtraction only, two digits each, never a negative answer: the point is a person who is awake enough
 * to add 34 and 27, not a person who enjoys arithmetic. The screen decides how the question is written; this returns
 * the numbers so the copy stays a copy decision.
 */
object DawnPuzzle {

    data class Problem(val left: Int, val op: Char, val right: Int) {
        val answer: Int get() = if (op == '+') left + right else left - right
    }

    /** The next problem. [random] is a [kotlin.random.Random] so a test can pin a sequence. */
    fun next(random: kotlin.random.Random = kotlin.random.Random.Default): Problem {
        val a = random.nextInt(11, 90)
        val b = random.nextInt(11, 90)
        // Subtraction is built from the larger number so the answer is never negative; addition stays as drawn.
        return if (random.nextBoolean()) Problem(a, '+', b)
        else if (a >= b) Problem(a, '-', b) else Problem(b, '-', a)
    }

    /** Whether a typed answer is the right one. The keypad can only produce digits, so the comparison is numeric. */
    fun accepts(problem: Problem, typed: String): Boolean = typed.trim().toIntOrNull() == problem.answer
}
