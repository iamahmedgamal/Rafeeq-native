package eg.rafeeq.app.worship

/**
 * Plays one ayah at a time. The Android implementation drives the media session and the notification;
 * until it exists nothing plays and the caller shows the tilawa error, which is the state the user gets
 * on a device that cannot reach the CDN either.
 */
interface AudioEngine {
    /** True when playback started. [onEnded] fires when the ayah finishes, [onError] when it cannot play. */
    fun play(urls: List<String>, onEnded: () -> Unit, onError: (String) -> Unit): Boolean
    fun pause()
    fun stop()

    /**
     * Who is playing right now, or null. Two screens share this engine - the mushaf reader and the listen tab -
     * and one MediaPlayer between them, so a button that keeps its own private "playing" flag can show a stream
     * that another screen already stopped. A screen reads this instead of guessing.
     */
    val playingOwner: kotlinx.coroutines.flow.StateFlow<String?> get() = NOBODY_PLAYING

    /** Start, claiming playback for [owner]. Default implementation keeps every existing engine compiling. */
    fun playOwned(urls: List<String>, owner: String, onEnded: () -> Unit, onError: (String) -> Unit): Boolean =
        play(urls, onEnded, onError)

    /**
     * Stop only if [owner] is the one playing. A screen that closes must not silence another screen's stream: the
     * reader used to call stop() on dispose and take the listen tab's audio with it.
     */
    fun stopOwned(owner: String) { stop() }

    companion object {
        val NOBODY_PLAYING: kotlinx.coroutines.flow.StateFlow<String?> =
            kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    }
}

object NoAudioEngine : AudioEngine {
    override fun play(urls: List<String>, onEnded: () -> Unit, onError: (String) -> Unit) = false
    override fun pause() {}
    override fun stop() {}
}

/** One ayah of a page, with the URLs it can be played from (primary then mirror). */
data class QueuedAyah(val surah: Int, val n: Int, val surahName: String, val urls: List<String>)

/**
 * The page's ayahs as a play queue (Worship.jsx:1044-1060): play from an index, step to the next, and
 * know when the page is finished so the reader can advance to the next page.
 */
object AyahQueue {
    /** Legacy's copy for a player that will not start (Worship.jsx:1478). */
    const val PLAY_FAILED = "تعذر تشغيل التلاوة. تأكد من الإنترنت وجرّب مرة تانية."

    fun of(page: MushafPage?, reciterId: String): List<QueuedAyah> =
        page?.ayahs?.map { a ->
            QueuedAyah(a.sura, a.n, WorshipData.SURAHS.getOrNull(a.sura - 1)?.name ?: a.surah.ifBlank { page.surahName }, WorshipData.buildEveryAyahUrls(reciterId, a.sura, a.n))
        } ?: emptyList()

    /** The index after [current], or null when this was the last ayah on the page. */
    fun next(queue: List<QueuedAyah>, current: Int): Int? {
        if (current < 0) return if (queue.isEmpty()) null else 0
        return if (current + 1 < queue.size) current + 1 else null
    }

    /** The index clamped into the queue, so a stale index never reads past the end. */
    fun clamp(queue: List<QueuedAyah>, index: Int): Int? {
        if (queue.isEmpty()) return null
        return index.coerceIn(0, queue.size - 1)
    }

    /** What an ayah end leads to (Worship.jsx:519-528). */
    sealed interface AyahEnd {
        /** The next ayah on the page starts. */
        data class Play(val idx: Int) : AyahEnd
        /** The page was finished: turn to the next page, whose first ayah then starts. */
        data object TurnPage : AyahEnd
        /** Nothing follows: playback stops. */
        data object Stop : AyahEnd
    }

    /**
     * What happens when the ayah at [current] finishes (Worship.jsx:519-528). The next ayah on the
     * page plays; the last ayah turns the page when [autoAdvance] is on and a next page exists -
     * legacy does this with no switch of its own, [autoAdvance] is the switch the port adds. As in
     * legacy, a page with no ayahs never turns itself.
     */
    fun afterEnded(queue: List<QueuedAyah>, current: Int, page: Int, autoAdvance: Boolean): AyahEnd {
        val n = next(queue, current)
        return when {
            n != null -> AyahEnd.Play(n)
            autoAdvance && queue.isNotEmpty() && page < MushafIndex.TOTAL_PAGES -> AyahEnd.TurnPage
            else -> AyahEnd.Stop
        }
    }
}
