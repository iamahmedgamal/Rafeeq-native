package eg.rafeeq.app.dawn

/**
 * The two things a Fajr photo is allowed to be, and how sure the model has to be before the ladder counts it.
 *
 * The numbers are main's, measured on the exact file that ships in `assets/efficientnet_lite0_int8.tflite`
 * (28 Dec 2026): 33 rugs, 38 basins, 70 negatives, two passes per shot. A rug passed at 79% and a basin at 74% in
 * normal light with zero false accepts on the negatives; in the dark the basin fell to 39%, which is why the light
 * gate in [DawnLadder] comes before the model is even asked.
 *
 * The class indices are ImageNet's own: 741 `prayer rug`, 896 `washbasin`. `assets/labels.txt` is the model's label
 * file with `background` on line 1, so index i sits on line i+2 - [DawnAssetsTest] pins both the file and the
 * offsets, because a silently swapped model would otherwise turn every morning into «مش متحقق».
 */
object DawnThresholds {
    const val RUG_INDEX = 741
    const val BASIN_INDEX = 896

    /** 0.30 / 0.25, from the measurement. Low enough for a 5am photo, high enough that the 70 negatives stay out. */
    const val RUG_PROBABILITY = 0.30f
    const val BASIN_PROBABILITY = 0.25f
}

/** Which proof the photo carries. Both count the same; the difference is for the log, not for the person. */
enum class DawnSubject { RUG, BASIN }

/** What one photo concluded. The ladder only reads [Confident]; the rest is what the screen says and the log keeps. */
sealed interface DawnVerdict {
    data class Confident(val subject: DawnSubject, val probability: Float) : DawnVerdict
    /** Not sure. The alarm keeps ringing with «قرّب / ولّع النور» rather than waiting on anything. */
    data class Unsure(val rug: Float, val basin: Float) : DawnVerdict
}

/**
 * The decision, pulled out of the interpreter so it is a test and not a phone: given the two probabilities, is this
 * a prayer rug, a washbasin, or neither?
 */
object DawnVerdictRule {

    fun decide(rug: Float, basin: Float): DawnVerdict {
        val rugPasses = rug >= DawnThresholds.RUG_PROBABILITY
        val basinPasses = basin >= DawnThresholds.BASIN_PROBABILITY
        return when {
            // Both over the line: the higher one wins. The two classes never co-occur in a real frame, and taking the
            // larger keeps the log honest about which one the model actually saw.
            rugPasses && basinPasses ->
                if (rug >= basin) DawnVerdict.Confident(DawnSubject.RUG, rug)
                else DawnVerdict.Confident(DawnSubject.BASIN, basin)
            rugPasses -> DawnVerdict.Confident(DawnSubject.RUG, rug)
            basinPasses -> DawnVerdict.Confident(DawnSubject.BASIN, basin)
            else -> DawnVerdict.Unsure(rug = rug, basin = basin)
        }
    }

    /** The larger of two passes, per class: running crop and letterbox and keeping the best is worth 3-9 points. */
    fun best(first: Float, second: Float): Float = if (first >= second) first else second
}
