package eg.rafeeq.app.dawn

/**
 * Every number the dawn check decides with. None of them is a guess: each one
 * comes from DawnCalibration, which scores synthetic versions of the same scene
 * (light, angle, blur, noise) against a different scene and prints the two
 * distributions. The constants below are the gap between those distributions,
 * with the measured values beside them.
 */
object DawnThresholds {
    /** Below this the frame is too dark to carry a fingerprint. */
    const val MIN_BRIGHTNESS = 0.10f
    /**
     * There is no upper cut-off worth having: a blown-out frame loses its contrast
     * and sharpness by itself, and those two are already gates. Cutting on brightness
     * alone rejected a correctly-exposed morning bathroom (bright x1.50 scored 0.924
     * and still came back UNCLEAR).
     */
    const val MAX_BRIGHTNESS = 1.00f
    /** A flat wall: no structure to recognise, so the frame proves nothing. */
    const val MIN_CONTRAST = 0.045f
    /** Blur and darkness both crush edges; under this, nothing is compared. */
    const val MIN_SHARPNESS = 0.012f

    /**
     * Measured by DawnCalibration on the synthetic set (two bathrooms, light x0.65
     * and x1.30, +-8 degrees, 14 px shift, blur 2 and 4, noise 12):
     *   same place  min 0.755   max 1.000
     *   other place max 0.617   (B dim 0.612, B rotated 0.614)
     * The threshold sits in the middle of that gap, not at its edge: 0.70 is 0.055
     * above the worst "other" and 0.055 below the worst "same".
     */
    const val MATCH_AT = 0.70f
    /** Below this the frame is clearly somewhere else. Between the two: ask again. */
    const val NO_MATCH_BELOW = 0.64f

    /** Consecutive good frames before the alarm lets go, so one lucky frame is not proof. */
    const val CONSECUTIVE_FRAMES = 3
    /** After this, the attempt ends. The user is never held in front of a phone. */
    const val GIVE_UP_AFTER_MS = 45_000L
    /**
     * Unusable frames for this long end the attempt instead of asking forever. It is a DURATION, not a count of
     * frames: the camera delivers 15-30 frames a second, so the old "40 frames" ended the attempt after about
     * 1.5-3 seconds - two seconds of a covered lens was enough to finish the check without ever seeing the room.
     */
    const val UNUSABLE_MS_BEFORE_GIVING_UP = 8_000L
    /**
     * How long the good frames of a streak have to span. Three frames at 30 fps is a tenth of a second, which
     * proves nothing about a person being up; the streak has to hold for a second of real time.
     */
    const val CONSECUTIVE_HOLD_MS = 1_000L

    const val W_HISTOGRAM = 0.40f
    const val W_EDGES = 0.25f
    const val W_HASH = 0.35f
}

/** The three parts of one score, kept apart so a failure can say which part failed. */
data class DawnScoreParts(val histogram: Float, val edges: Float, val hash: Float)

object DawnMatcher {

    fun parts(reference: DawnDescriptor, candidate: DawnDescriptor): DawnScoreParts =
        DawnScoreParts(
            histogram = histogramSimilarity(reference, candidate),
            edges = edgeSimilarity(reference, candidate),
            hash = layoutSimilarity(reference, candidate),
        )

    fun matchScore(reference: DawnDescriptor, candidate: DawnDescriptor): Float {
        val p = parts(reference, candidate)
        return (DawnThresholds.W_HISTOGRAM * p.histogram +
            DawnThresholds.W_EDGES * p.edges +
            DawnThresholds.W_HASH * p.hash).coerceIn(0f, 1f)
    }

    /** 1 - half the L1 distance of two normalised histograms, averaged over the cells. */
    fun histogramSimilarity(a: DawnDescriptor, b: DawnDescriptor): Float {
        if (a.histograms.size != b.histograms.size) return 0f
        val perCell = a.hueBins * a.satBins
        var sum = 0f
        for (cell in 0 until a.cells * a.cells) {
            var l1 = 0f
            for (k in 0 until perCell) {
                l1 += kotlin.math.abs(
                    a.histograms[cell * perCell + k] - b.histograms[cell * perCell + k],
                )
            }
            sum += 1f - (l1 / 2f).coerceIn(0f, 1f)
        }
        return sum / (a.cells * a.cells)
    }

    /**
     * Edges compared as a shape, not as a level: both maps are normalised to sum 1
     * first, so a dimmer or slightly blurred frame that still has its edges in the
     * same cells scores high, while a scene whose edges sit elsewhere scores low.
     * (Measured before this change: blur 4 on the same place scored 0.546 while a
     * different bathroom scored 0.689 — the two distributions overlapped.)
     */
    fun edgeSimilarity(a: DawnDescriptor, b: DawnDescriptor): Float {
        if (a.edgeDensity.size != b.edgeDensity.size) return 0f
        val sa = a.edgeDensity.sum()
        val sb = b.edgeDensity.sum()
        if (sa <= 1e-6f || sb <= 1e-6f) return 0f
        var l1 = 0f
        for (i in a.edgeDensity.indices) {
            l1 += kotlin.math.abs(a.edgeDensity[i] / sa - b.edgeDensity[i] / sb)
        }
        return (1f - (l1 / 2f).coerceIn(0f, 1f))
    }

    /**
     * Layout compared as a cosine over a +/-1 cell shift window, so a step to the
     * side does not read as a different room. Returns 0..1.
     */
    fun layoutSimilarity(a: DawnDescriptor, b: DawnDescriptor): Float {
        val g = DawnDescriptor.GRID
        if (a.gridLuma.size != g * g || b.gridLuma.size != g * g) return 0f
        var best = -1f
        for (dy in -1..1) for (dx in -1..1) {
            var dot = 0f
            var na = 0f
            var nb = 0f
            for (row in 0 until g) for (col in 0 until g) {
                val ar = row
                val ac = col
                val br = row + dy
                val bc = col + dx
                val av = a.gridLuma[ar * g + ac]
                na += av * av
                if (br in 0 until g && bc in 0 until g) {
                    val bv = b.gridLuma[br * g + bc]
                    dot += av * bv
                    nb += bv * bv
                }
            }
            if (na > 1e-6f && nb > 1e-6f) {
                val cos = dot / (kotlin.math.sqrt(na) * kotlin.math.sqrt(nb))
                if (cos > best) best = cos
            }
        }
        return ((best + 1f) / 2f).coerceIn(0f, 1f)
    }

    fun hashSimilarity(a: DawnDescriptor, b: DawnDescriptor): Float {
        val hamming = java.lang.Long.bitCount(a.dHash xor b.dHash)
        return 1f - hamming / 64f
    }
}

/**
 * What the alarm is allowed to do with one frame. There are exactly four answers, and only ONE of them is proof
 * that the person got up: [provesDawn] is the property the proof screen must read, never the enum name.
 *
 * The distinction is the whole point of the feature: "the camera could not finish the check" (permission refused,
 * a covered lens, a timeout, a camera that never opened, the person asking for help) is NOT "the person got up".
 * The screen may stop the ringing in that case - nobody is left holding a phone - but the Fajr proof is not
 * granted, and that is what [provesDawn] says.
 */
enum class DawnOutcome {
    /** This frame is the registered place, and the streak held long enough. The only outcome that proves anything. */
    MATCH,
    /** A clear frame of somewhere else: keep the alarm on and keep asking. */
    NO_MATCH,
    /** Too dark, too flat or too blurred to judge: ask for a better view, keep the alarm on. */
    UNCLEAR,
    /**
     * The check could not be completed: camera gone, permission gone, a timeout, an unreadable frame, or the
     * person asking for help. NOT verified - see [provesDawn].
     */
    EMERGENCY;

    /**
     * Whether this outcome may be shown, credited or stored as "the person was up for Fajr". Only [MATCH].
     * Written as a property so no screen has to decide it again, and so the one wrong answer is a test failure
     * here instead of a granted proof on a phone.
     */
    val provesDawn: Boolean get() = this == MATCH
}

object DawnJudge {
    /**
     * Score and quality together, and never the score alone: a flat wall or a dark
     * room can land anywhere on the score scale, and reading that number as "not the
     * place" would hold a person in front of a ringing phone for something the camera
     * could not see. An unusable frame is UNCLEAR before any score is looked at.
     */
    fun judge(score: Float, quality: DawnQuality): DawnOutcome = when {
        !quality.usable -> DawnOutcome.UNCLEAR
        score >= DawnThresholds.MATCH_AT -> DawnOutcome.MATCH
        score < DawnThresholds.NO_MATCH_BELOW -> DawnOutcome.NO_MATCH
        else -> DawnOutcome.UNCLEAR
    }
}

/**
 * The state of one Fajr attempt: how many good frames in a row, how long the
 * person has been standing there, and when to give up and open the alarm.
 *
 * Fail-open is a rule here, not a courtesy: DawnOutcome.EMERGENCY is returned
 * for a missing frame source, a timeout, a permission loss, or too many unusable
 * frames — and the alarm stops. Nothing in this class can leave a person locked
 * in front of a ringing phone.
 */
class DawnVerification(
    private val references: List<DawnDescriptor>,
    private var startedAtMs: Long,
) {
    init {
        require(references.isNotEmpty()) { "no registered place" }
    }

    private var streak = 0
    private var streakStartedAtMs = 0L
    private var unusableSinceMs = -1L
    private var lastScore = 0f
    private var lastParts: DawnScoreParts? = null
    private var best = 0f

    /** Frames the caller fed in, for the screen's own debugging line. */
    var framesSeen: Int = 0
        private set

    fun score(frame: DawnImage): Float {
        val candidate = DawnDescriptors.describe(frame)
        var top = 0f
        for (ref in references) {
            val s = DawnMatcher.matchScore(ref, candidate)
            if (s > top) {
                top = s
                lastParts = DawnMatcher.parts(ref, candidate)
            }
        }
        return top
    }

    /**
     * One frame in, one decision out. The caller renders DawnOutcome and, on
     * DawnOutcome.EMERGENCY, stops the adhan.
     */
    fun onFrame(frame: DawnImage, nowMs: Long): DawnOutcome {
        framesSeen++
        if (nowMs - startedAtMs >= DawnThresholds.GIVE_UP_AFTER_MS) return DawnOutcome.EMERGENCY

        val quality = DawnQualityMeter.measure(frame)
        if (!quality.usable) {
            streak = 0
            // Measured in time, not in frames: a covered lens must not end the check before the person has had a
            // chance to uncover it, and it must not take a minute of frames to end it either.
            if (unusableSinceMs < 0L) unusableSinceMs = nowMs
            if (nowMs - unusableSinceMs >= DawnThresholds.UNUSABLE_MS_BEFORE_GIVING_UP) return DawnOutcome.EMERGENCY
            return DawnOutcome.UNCLEAR
        }
        unusableSinceMs = -1L

        val score = score(frame)
        lastScore = score
        if (score > best) best = score
        return when (DawnJudge.judge(score, quality)) {
            DawnOutcome.MATCH -> {
                if (streak == 0) streakStartedAtMs = nowMs
                streak++
                // Enough frames AND long enough in real time: a tenth of a second of a lucky frame is not proof.
                val held = nowMs - streakStartedAtMs >= DawnThresholds.CONSECUTIVE_HOLD_MS
                if (streak >= DawnThresholds.CONSECUTIVE_FRAMES && held) DawnOutcome.MATCH else DawnOutcome.UNCLEAR
            }
            DawnOutcome.NO_MATCH -> {
                streak = 0
                DawnOutcome.NO_MATCH
            }
            else -> {
                streak = 0
                DawnOutcome.UNCLEAR
            }
        }
    }

    /**
     * The camera could not open, or the permission went away: the attempt ends, and it is NOT a verified dawn.
     * The screen stops the ringing; the proof is not granted ([DawnOutcome.provesDawn] is false).
     */
    fun cameraUnavailable(): DawnOutcome = DawnOutcome.EMERGENCY

    /** The person pressed «مش قادر أصوّر»: the ringing stops, and it is NOT a verified dawn. */
    fun userAskedForHelp(): DawnOutcome = DawnOutcome.EMERGENCY

    /**
     * Starts the attempt again on the same instance, for the screen's «جرّب تاني».
     *
     * A retry used to reuse this object as it stood: the streak, the deadline and the unusable clock were all
     * counted from the FIRST attempt, so a retry after 45 seconds ended immediately and a retry after two good
     * frames needed one more instead of three. Everything is measured from [nowMs] again.
     */
    fun restart(nowMs: Long) {
        startedAtMs = nowMs
        streak = 0
        streakStartedAtMs = 0L
        unusableSinceMs = -1L
        lastScore = 0f
        lastParts = null
        best = 0f
        framesSeen = 0
    }

    fun lastScoreValue(): Float = lastScore

    fun bestScore(): Float = best

    fun lastScoreParts(): DawnScoreParts? = lastParts

    fun streakNow(): Int = streak
}
