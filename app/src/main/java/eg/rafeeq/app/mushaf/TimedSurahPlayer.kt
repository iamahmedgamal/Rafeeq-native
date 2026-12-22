package eg.rafeeq.app.mushaf

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException

/**
 * Plays one whole surah from a single file and reports which ayah is sounding,
 * so the reader can move its highlight with the voice.
 *
 * Why a separate class instead of a new mode inside [MushafPlaybackController]:
 * that controller plays a queue of one file per ayah, where "the current ayah"
 * is simply "the current track". A timed surah is one file for the whole surah,
 * so the current ayah can only come from [AyahTimeline] and the player position.
 * Keeping it separate means the existing queue player is untouched, and this
 * one has one job.
 *
 * The same rule that governs the queue player governs this one: NOTHING plays
 * unless [play] is called. [load] prepares silently; [stop] silences. A caller
 * that switches between the two players must stop the other one first, so two
 * MediaPlayers never sound together.
 *
 * Seek is free: the file is one continuous track and the timeline is in the
 * same millisecond clock, so seeking to an ayah is `seekTo(startOfAyah)`.
 *
 * No new dependency: android.media.MediaPlayer, like the module's other engine.
 */
class TimedSurahPlayer(
    private val store: SurahAudioStore,
    private val api: Mp3QuranV4
) {

    enum class State { IDLE, LOADING, PLAYING, PAUSED }

    interface Listener {
        /** [ayah] is null while loading or before the first ayah of the file starts. */
        fun onTimedPlaybackChanged(state: State, ayah: Int?, positionMs: Long, durationMs: Long)
    }

    private var player: MediaPlayer? = null
    private var timeline: AyahTimeline? = null
    private var recitationCode: String = ""
    private var surah: Int = 0
    private var playing = false
    private var released = false

    private val handler = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<Listener>()

    init {
        // One player only: the listen/adhan start stops this player through the registry.
        eg.rafeeq.app.worship.ui.ListenPlayback.registerExternalStopper(this) { stop() }
    }

    var state: State = State.IDLE
        private set

    /** The ayah the highlight should follow, as of the last tick. */
    var currentAyah: Int? = null
        private set

    fun addListener(l: Listener) {
        listeners += l
        l.onTimedPlaybackChanged(state, currentAyah, positionMs(), durationMs())
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }

    /**
     * Prepares [surah] of [recitationCode]: the downloaded file when it is on
     * the device, otherwise the URL the API answers with. The timings come
     * from the stored sidecar first and the API second, so a downloaded surah
     * needs no network at all. Blocking: call it off the main thread.
     */
    fun load(recitationCode: String, surah: Int): Boolean {
        stop()
        released = false
        this.recitationCode = recitationCode
        this.surah = surah
        emit(State.LOADING)

        val storedTimings = store.storedTimings(recitationCode, surah)
        timeline = storedTimings?.let { AyahTimeline.of(api.parseAyahTimings(it)) }

        val local: File? = if (store.isDownloaded(recitationCode, surah)) {
            store.audioFile(recitationCode, surah)
        } else null

        val source: String = local?.absolutePath ?: run {
            val audio = when (val outcome = api.surahAudio(recitationCode, surah)) {
                is Mp3QuranV4.Outcome.Ok -> outcome.value
                is Mp3QuranV4.Outcome.Failed -> return fail()
            }
            if (timeline == null) {
                val spans = when (val outcome = api.ayahTimings(recitationCode, surah)) {
                    is Mp3QuranV4.Outcome.Ok -> outcome.value
                    is Mp3QuranV4.Outcome.Failed -> emptyList()
                }
                timeline = AyahTimeline.of(spans)
            }
            audio.url
        }

        val mp = try {
            MediaPlayer()
        } catch (_: Exception) {
            return fail()
        }
        player = mp
        return try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            if (local != null) mp.setDataSource(local.absolutePath) else mp.setDataSource(source)
            mp.setOnCompletionListener {
                stop()
            }
            mp.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            mp.prepare()
            state = State.PAUSED
            emit(State.PAUSED)
            true
        } catch (_: IOException) {
            fail()
        } catch (_: IllegalStateException) {
            fail()
        } catch (_: RuntimeException) {
            fail()
        }
    }

    /** Starts (or restarts) the loaded surah. The only entry point that makes sound. */
    fun play(): Boolean {
        val mp = player ?: return false
        // A second play stops the first and removes its row (radio/surah).
        eg.rafeeq.app.worship.ui.ListenPlayback.stopAll()
        eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal(except = this)
        return try {
            mp.start()
            playing = true
            state = State.PLAYING
            emit(State.PLAYING)
            scheduleTick()
            true
        } catch (_: IllegalStateException) {
            false
        }
    }

    fun pause() {
        val mp = player ?: return
        if (!playing) return
        try {
            mp.pause()
        } catch (_: IllegalStateException) {
            return
        }
        playing = false
        state = State.PAUSED
        handler.removeCallbacks(tick)
        emit(State.PAUSED)
    }

    fun resume() {
        if (state != State.PAUSED || player == null) return
        play()
    }

    fun stop() {
        handler.removeCallbacks(tick)
        playing = false
        try {
            player?.stop()
        } catch (_: IllegalStateException) {
        } catch (_: RuntimeException) {
        }
        player?.release()
        player = null
        timeline = null
        currentAyah = null
        if (state != State.IDLE) {
            state = State.IDLE
            emit(State.IDLE)
        }
    }

    fun release() {
        released = true
        stop()
        listeners.clear()
    }

    /** Jumps to [ayah] and keeps playing if it was playing. */
    fun seekToAyah(ayah: Int): Boolean {
        val mp = player ?: return false
        val target = timeline?.seekTargetForAyah(ayah) ?: return false
        return try {
            mp.seekTo(target.toInt())
            currentAyah = ayah
            emit(state)
            true
        } catch (_: IllegalStateException) {
            false
        }
    }

    /** One press forward: the next ayah that starts after the one sounding. */
    fun nextAyah(): Boolean {
        val next = timeline?.nextAyahAfter(positionMs()) ?: return false
        return seekToAyah(next)
    }

    /** One press back: the previous ayah, or the start of this one after a few seconds. */
    fun previousAyah(): Boolean {
        val prev = timeline?.previousAyahBefore(positionMs()) ?: return false
        return seekToAyah(prev)
    }

    /** The timeline in use, for a screen that wants to show the whole ayah list. */
    fun timelineOrNull(): AyahTimeline? = timeline

    private val tick = object : Runnable {
        override fun run() {
            if (!playing) return
            val ms = positionMs()
            val ayah = timeline?.highlightAt(ms)
            if (ayah != currentAyah) {
                currentAyah = ayah
                emit(state)
            }
            scheduleTick()
        }
    }

    private fun scheduleTick() {
        handler.removeCallbacks(tick)
        if (playing && !released) handler.postDelayed(tick, TICK_MS)
    }

    private fun positionMs(): Long = try {
        player?.currentPosition?.toLong() ?: 0L
    } catch (_: IllegalStateException) {
        0L
    }

    private fun durationMs(): Long = try {
        player?.duration?.toLong() ?: 0L
    } catch (_: IllegalStateException) {
        0L
    }

    private fun fail(): Boolean {
        handler.removeCallbacks(tick)
        playing = false
        try {
            player?.release()
        } catch (_: RuntimeException) {
        }
        player = null
        timeline = null
        currentAyah = null
        state = State.IDLE
        emit(State.IDLE)
        return false
    }

    private fun emit(newState: State) {
        state = newState
        val ms = positionMs()
        val duration = durationMs()
        val ayah = currentAyah
        listeners.forEach { l ->
            try {
                l.onTimedPlaybackChanged(newState, ayah, ms, duration)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        /** Four ticks a second: fast enough for a highlight, cheap enough for a phone. */
        const val TICK_MS = 250L
    }
}
