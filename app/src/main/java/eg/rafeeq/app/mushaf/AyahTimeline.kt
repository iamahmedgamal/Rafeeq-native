package eg.rafeeq.app.mushaf

/**
 * The ayah timings of one surah file, ready to answer "which ayah is sounding
 * at millisecond t".
 *
 * This is the piece that turns one continuous recitation file into a
 * highlight that follows the voice. It is deliberately a plain Kotlin class
 * with no player and no UI: the reading screen already knows how to draw a
 * highlighted ayah, and the player only has to hand it the current ayah
 * number as the file plays.
 *
 * Rules that come from the source (docs.mp3quran.net/sync-with-timings, read
 * 2026-12-21), not invented here:
 *  - Times are milliseconds from the start of the file; the player's position
 *    is the same clock, so a seek needs no adjustment.
 *  - Ayah 0 is the basmalah and -1 the isti'adhah: they are part of the file
 *    but are not ayahs of the surah, so [ayahAt] never returns them.
 *  - A pause between ayahs has no entry, and words that share a sound overlap.
 *    So a lookup inside a gap finds nothing, and [highlightAt] holds the last
 *    ayah that was heard instead of clearing the highlight mid-recitation.
 *  - Times can be off by up to ~50 ms, so nothing here assumes exact edges.
 */
class AyahTimeline private constructor(private val spans: List<Mp3QuranV4.AyahSpan>) {

    /** Ayahs with timing, in the order they sound (basmalah/isti'adhah excluded). */
    val ayahs: List<Int> = spans.filter { it.ayah >= 1 }.map { it.ayah }

    val isEmpty: Boolean get() = ayahs.isEmpty()

    /** End of the last entry, for a progress bar that has no duration from the file yet. */
    val endMs: Long = spans.lastOrNull()?.endMs ?: 0L

    /** The entry that contains [ms] (start inclusive, end exclusive), or null in a gap. */
    fun spanAt(ms: Long): Mp3QuranV4.AyahSpan? {
        val idx = lastStartingAtOrBefore(ms)
        if (idx < 0) return null
        val span = spans[idx]
        // Overlaps (idgham across words) mean an earlier entry can still be
        // sounding; the one that started last is the one being recited.
        return if (ms < span.endMs) span else null
    }

    /** The ayah sounding at [ms], or null in a gap or during the basmalah. */
    fun ayahAt(ms: Long): Int? = spanAt(ms)?.ayah?.takeIf { it >= 1 }

    /**
     * What the reader should highlight at [ms]: the sounding ayah, or, inside
     * a gap, the last ayah that started (so the highlight never blinks off
     * between two ayahs). Null before the first ayah starts.
     */
    fun highlightAt(ms: Long): Int? {
        val idx = lastStartingAtOrBefore(ms)
        if (idx < 0) return null
        for (i in idx downTo 0) {
            val ayah = spans[i].ayah
            if (ayah >= 1) return ayah
        }
        return null
    }

    /** Start of [ayah] in the file, or null when this surah has no timing for it. */
    fun startOfAyah(ayah: Int): Long? = spans.firstOrNull { it.ayah == ayah }?.startMs

    /** Where a seek to [ayah] should land: its start, or null when it has no timing. */
    fun seekTargetForAyah(ayah: Int): Long? = startOfAyah(ayah)

    /**
     * The ayah a "next ayah" press should go to: the first ayah that starts
     * after the one sounding at [ms]; null at the end of the surah.
     */
    fun nextAyahAfter(ms: Long): Int? {
        val current = ayahAt(ms) ?: highlightAt(ms)
        if (current == null) return ayahs.firstOrNull()
        val start = startOfAyah(current) ?: return null
        return spans.firstOrNull { it.ayah >= 1 && it.startMs > start }?.ayah
    }

    /** The ayah a "previous ayah" press should go to, restarting [current] first. */
    fun previousAyahBefore(ms: Long, restartWindowMs: Long = 3_000L): Int? {
        val current = ayahAt(ms) ?: highlightAt(ms) ?: return ayahs.firstOrNull()
        val start = startOfAyah(current) ?: return null
        if (ms - start > restartWindowMs) return current
        val before = spans.lastOrNull { it.ayah >= 1 && it.startMs < start }?.ayah
        return before ?: current
    }

    /** How far into the sounding ayah [ms] is, 0..1 (0 in a gap). */
    fun fractionInAyah(ms: Long): Float {
        val span = spanAt(ms) ?: return 0f
        val length = (span.endMs - span.startMs).toFloat()
        if (length <= 0f) return 0f
        return ((ms - span.startMs) / length).coerceIn(0f, 1f)
    }

    /** Index of the entry that starts at or before [ms]; -1 before the first one. */
    private fun lastStartingAtOrBefore(ms: Long): Int {
        if (spans.isEmpty() || ms < spans[0].startMs) return -1
        var lo = 0
        var hi = spans.size - 1
        var best = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (spans[mid].startMs <= ms) {
                best = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        return best
    }

    companion object {
        /**
         * Builds a timeline from parsed entries, sorted by start time.
         * Returns null when nothing usable is left: a file with no timing
         * must fall back to plain playback, not to a stuck highlight.
         */
        fun of(spans: List<Mp3QuranV4.AyahSpan>): AyahTimeline? {
            val usable = spans.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
            if (usable.none { it.ayah >= 1 }) return null
            return AyahTimeline(usable)
        }
    }
}
