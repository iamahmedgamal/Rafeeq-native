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
            QueuedAyah(a.sura, a.n, a.surah.ifBlank { page.surahName }, WorshipData.buildEveryAyahUrls(reciterId, a.sura, a.n))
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
}
