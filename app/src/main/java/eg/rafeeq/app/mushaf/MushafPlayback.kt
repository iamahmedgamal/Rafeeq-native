package eg.rafeeq.app.mushaf

/**
 * One recitation player for the Mushaf (and the listening screen): a single
 * state machine with one rule that overrides everything else.
 *
 * THE NO-AUTOPLAY RULE (Ahmed's clarified bug report, 2026-12-09 — "open a
 * surah, press Back, audio plays at random"): NOTHING plays unless the user
 * starts it. Opening a page, opening a surah, pressing Back, reopening the
 * app, or adopting a playing service state must never start sound. A play
 * press goes through [playFromAyah] / [playSurah]; a stop press (or Back
 * from the reader, or the single toggle) goes through [stop]. Resume is a
 * separate explicit call ([resume]) and is only valid when a track is
 * paused — it never invents a track from a remembered URL.
 *
 * Port of ~/workspace/rafeeq-phase1/src/utils/quranPlayer.js (playRecitation,
 * resumeRecitation, pauseRecitation, stopRecitation, appendRecitationQueue,
 * syncWithService) with the platform split kept: this class owns state and
 * queue-building; the actual sound lives behind [MushafAudioEngine], which
 * the app wires to android.media.MediaPlayer (+ a foreground-service
 * notification for lock-screen stop) and which tests replace with a fake.
 * The engine must not auto-play on its own either: it plays only what
 * [MushafPlaybackController.playFromAyah] hands it.
 */
class MushafPlaybackController(
    private val engine: MushafAudioEngine,
    private val reciters: List<MushafReciters.Reciter> = MushafReciters.ALL_16
) {
    /** Single play/stop toggle state — one button, one truth. */
    enum class State { IDLE, LOADING, PLAYING, PAUSED }

    data class Track(
        val url: String,
        val alternatives: List<String>,
        val title: String,
        val sura: Int,
        val ayah: Int,
        val page: Int
    )

    interface Listener {
        /** Fired on every state/track change; the UI mirrors this, never its own guess. */
        fun onPlaybackChanged(state: State, track: Track?)
    }

    var state: State = State.IDLE
        private set
    var currentTrack: Track? = null
        private set
    var currentQueue: List<Track> = emptyList()
        private set

    private val listeners = mutableSetOf<Listener>()

    fun addListener(l: Listener) {
        listeners += l
        l.onPlaybackChanged(state, currentTrack)
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }

    private fun emit() {
        listeners.forEach { try { it.onPlaybackChanged(state, currentTrack) } catch (_: Exception) { } }
    }

    /**
     * Starts recitation at one ayah and continues through the rest of the
     * page's ayahs (then the caller tops the queue up page by page — see
     * [appendTracks]). [pageAyahs] is the page's ayah list in order
     * (from [MushafAyahinfo.PageMeta]); [startIndex] is the long-pressed
     * ayah's position in it. The first track's alternatives are the mirror
     * hosts, so one dead host hands over instead of leaving a gap.
     */
    fun playFromAyah(
        reciterId: String,
        page: Int,
        pageAyahs: List<MushafAyahinfo.PageAyah>,
        startIndex: Int
    ): Boolean {
        val reciter = MushafReciters.byId(reciterId) ?: MushafReciters.default()
        if (pageAyahs.isEmpty()) return false
        val start = startIndex.coerceIn(0, pageAyahs.size - 1)
        val queue = pageAyahs.drop(start).map { ayah ->
            val urls = MushafReciters.ayahAudioUrls(reciter, ayah.sura, ayah.numberInSurah)
            Track(
                url = urls.first(),
                alternatives = urls.drop(1),
                title = "${ayah.surahNameAr} — آية ${ayah.numberInSurah}",
                sura = ayah.sura,
                ayah = ayah.numberInSurah,
                page = page
            )
        }
        return playQueue(queue, reciter)
    }

    /** Plays a whole surah from its first ayah (listening screen path). */
    fun playSurah(reciterId: String, surah: Int, ayahCount: Int, page: Int): Boolean {
        val reciter = MushafReciters.byId(reciterId) ?: MushafReciters.default()
        if (ayahCount < 1) return false
        val queue = (1..ayahCount).map { ayah ->
            val urls = MushafReciters.ayahAudioUrls(reciter, surah, ayah)
            Track(
                url = urls.first(),
                alternatives = urls.drop(1),
                title = "سورة ${MushafConfig.surahForPage(page)} — آية $ayah",
                sura = surah, ayah = ayah, page = page
            )
        }
        return playQueue(queue, reciter)
    }

    private fun playQueue(queue: List<Track>, reciter: MushafReciters.Reciter): Boolean {
        if (queue.isEmpty()) return false
        // Adopting an already-playing identical track must not restart it
        // (Phase 1 quranPlayer.js: reopening while the service plays the
        // same URL takes over the state instead of replaying from the start).
        val first = queue.first()
        if (state == State.PLAYING && currentTrack?.url == first.url) return true
        currentQueue = queue
        currentTrack = first
        state = State.LOADING
        emit()
        val ok = engine.play(queue, reciter.nameAr)
        state = if (ok) State.PLAYING else State.IDLE
        if (!ok) {
            currentTrack = null
            currentQueue = emptyList()
        }
        emit()
        return ok
    }

    /**
     * Extends the playing queue without touching what is audible (the
     * reader tops it up a few pages ahead so a locked screen does not stop
     * at the page end). Duplicates are dropped — two overlapping top-ups
     * used to repeat the same ayahs with nothing to explain why.
     */
    fun appendTracks(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        val known = currentQueue.map { it.url }.toSet()
        val fresh = tracks.filter { it.url !in known }
        if (fresh.isEmpty()) return
        currentQueue = currentQueue + fresh
        engine.appendQueue(fresh)
    }

    /** Called by the engine when a track ends: advance, or go idle. */
    fun onTrackEnded() {
        val idx = currentQueue.indexOfFirst { it.url == currentTrack?.url }
        val next = currentQueue.getOrNull(idx + 1)
        if (next == null) {
            state = State.IDLE
            currentTrack = null
            currentQueue = emptyList()
            emit()
            return
        }
        currentTrack = next
        state = State.PLAYING
        emit()
    }

    /** Called by the engine when the track changes (e.g. notification skip). */
    fun onTrackChanged(track: Track) {
        currentTrack = track
        state = State.PLAYING
        emit()
    }

    /** Pause. Keeps the position: resume does not replay from the start. */
    fun pause() {
        if (state != State.PLAYING) return
        engine.pause()
        state = State.PAUSED
        emit()
    }

    /**
     * Resume — ONLY when a track is paused. When nothing is loaded there
     * is nothing to resume, and asking the engine anyway would make it
     * start whatever URL it still remembers: sound no press asked for.
     */
    fun resume() {
        if (state != State.PAUSED || currentTrack == null) return
        engine.resume()
        state = State.PLAYING
        emit()
    }

    /** The single stop: clears state and silences the engine. One button. */
    fun stop() {
        engine.stop()
        state = State.IDLE
        currentTrack = null
        currentQueue = emptyList()
        emit()
    }

    /** The single toggle the UI wires to its one play/stop button. */
    fun toggle(): Boolean {
        return when (state) {
            State.PLAYING, State.LOADING -> {
                stop()
                false
            }
            State.PAUSED -> {
                resume()
                true
            }
            State.IDLE -> false // Nothing to toggle: the UI starts via playFromAyah.
        }
    }

    val isPlaying: Boolean get() = state == State.PLAYING
}

/**
 * The sound itself, behind a seam. Production implementation: one
 * android.media.MediaPlayer (or the app's foreground service) that plays
 * the queue in order, tries [MushafPlaybackController.Track.alternatives]
 * when a URL fails, and reports back via the controller callbacks. It must
 * NEVER start playback except from [play], and must expose a stop that the
 * notification / lock screen can reach — the floating stop button in the
 * reader is the same [stop] call.
 */
interface MushafAudioEngine {
    /** Plays [queue] in order. Returns false when nothing could start. */
    fun play(queue: List<MushafPlaybackController.Track>, artist: String): Boolean
    fun pause()
    fun resume()
    fun stop()
    fun appendQueue(tracks: List<MushafPlaybackController.Track>)
}
