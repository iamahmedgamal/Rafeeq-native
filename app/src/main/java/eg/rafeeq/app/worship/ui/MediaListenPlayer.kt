package eg.rafeeq.app.worship.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.net.HttpURLConnection
import java.net.URL
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * The real [ListenPlayer]: one MediaPlayer streaming the surah MP3 or the
 * Cairo Quran radio. Before this existed the production screen fell back to
 * [SilentPlayer], so «تشغيل» changed the label and played nothing.
 *
 * A generation counter guards every callback: switching surah/server or
 * pressing stop invalidates the previous player's prepared/error events, so
 * a late callback can never flip the screen back to «playing».
 *
 * Radiojar (the Cairo Quran radio) 302-redirects every https entry point to
 * an http:// edge host carrying a short-lived token. Android refuses the
 * cleartext downgrade (targetSdk 36, no cleartext opt-in in the manifest)
 * and MediaPlayer does not follow it either, so the radio could never play:
 * «جارٍ التشغيل» then the unavailable line, on every server. The redirect
 * target serves the same stream over https (verified live 2026-12-14:
 * 200 audio/mpeg), so the redirect is resolved here, upgraded back to
 * https, and only then handed to MediaPlayer. The token is short-lived,
 * which is why this resolves fresh on every play instead of storing a URL.
 */
class MediaListenPlayer(context: Context? = null) : ListenPlayer {
    private val appContext = context?.applicationContext
    private var player: MediaPlayer? = null
    private var generation = 0
    private val main = Handler(Looper.getMainLooper())
    private var timeout: Runnable? = null
    private var focusRequest: AudioFocusRequest? = null
    private var currentOnError: ((String) -> Unit)? = null
    override var playing: Boolean = false
        private set

    private var prepared = false
    val paused: Boolean get() = prepared && !playing && player != null
    val preparing: Boolean get() = timeout != null && !prepared
    var requestedTitle: String = ""
        private set
    var requestedRadio: Boolean = false
        private set
    private var unseekable = false
    var buffering: Boolean = false
        private set
    // Owned by the active foreground service; cleared when that service is destroyed.
    internal var onTimelineChanged: (() -> Unit)? = null

    /**
     * The playing position and the track's length, for the home-screen widget's indicator.
     * Both answer 0 when nothing is prepared (a live stream has no length), so a reader never
     * has to know the player's state to ask.
     */
    val positionMs: Long get() = runCatching { player?.currentPosition?.toLong() ?: 0L }.getOrDefault(0L)
    val durationMs: Long get() = runCatching { player?.duration?.toLong() ?: 0L }.getOrDefault(0L)
    val canSeek: Boolean get() = prepared && !unseekable && durationMs > 0L

    /** Real seek on a prepared finite track. The session publishes the actual position on seek completion. */
    @Suppress("DEPRECATION")
    fun seekTo(positionMs: Long): Boolean {
        if (ListenPlayback.isRadio) return false
        val mp = player ?: return false
        val timeline = ListenTimeline.of(false, durationMs, this.positionMs, canSeek)
        val target = timeline.seekTarget(positionMs) ?: return false
        return runCatching {
            if (Build.VERSION.SDK_INT >= 26) mp.seekTo(target, MediaPlayer.SEEK_CLOSEST)
            else mp.seekTo(target.toInt())
            true
        }.getOrDefault(false)
    }

    override fun play(url: String, title: String, onError: (String) -> Unit, onPrepared: () -> Unit) =
        playWithin(url, title, PREPARE_TIMEOUT_MS, onError, onPrepared)

    /** A caller with a shared retry budget can shorten this attempt, never extend the existing timeout. */
    fun playWithin(url: String, title: String, maxPrepareMs: Long, onError: (String) -> Unit, onPrepared: () -> Unit) {
        stop()
        val gen = ++generation
        val radio = url.contains("radiojar")
        requestedTitle = title
        requestedRadio = radio
        currentOnError = onError
        // A stream that neither prepares nor errors used to leave the button
        // on «جارٍ التشغيل…» forever; the timeout copy existed but was never
        // wired. 20s covers a slow mobile handshake without hanging the UI.
        val giveUp = Runnable {
            if (gen != generation) return@Runnable
            terminalStop()
            onError(if (radio) ListenCopy.RADIO_TIMEOUT else ListenCopy.SURAH_CHECK_CONNECTION)
        }
        timeout = giveUp
        main.postDelayed(giveUp, maxPrepareMs.coerceIn(1L, PREPARE_TIMEOUT_MS))
        if (radio) {
            Thread {
                val resolved = resolveRadioUrl(url)
                main.post { if (gen == generation) startPlayer(resolved, radio, gen, onError, onPrepared) }
            }.start()
        } else {
            startPlayer(url, radio, gen, onError, onPrepared)
        }
    }

    private fun startPlayer(url: String, radio: Boolean, gen: Int, onError: (String) -> Unit, onPrepared: () -> Unit) {
        val mp = try {
            MediaPlayer()
        } catch (_: Exception) {
            terminalStop()
            onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_PLAY_FAILED)
            return
        }
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            mp.setDataSource(url)
            mp.setOnPreparedListener {
                if (gen != generation) return@setOnPreparedListener
                cancelTimeout()
                if (!requestFocus(gen)) {
                    terminalStop()
                    onError(WorshipChrome.tr("الصوت مش متاح دلوقتي. جرّب بعد ما تخلص المكالمة أو التشغيل التاني."))
                    return@setOnPreparedListener
                }
                try {
                    it.start()
                } catch (_: IllegalStateException) {
                    terminalStop()
                    onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_PLAY_FAILED)
                    return@setOnPreparedListener
                }
                prepared = true
                playing = true
                onPrepared()
            }
            // Android reports non-seekable media and stalls; the session must not claim a running
            // timeline while buffered, or offer a seek that this stream cannot honour.
            mp.setOnInfoListener { _, what, _ ->
                if (gen == generation) {
                    val changed = when (what) {
                        MediaPlayer.MEDIA_INFO_NOT_SEEKABLE -> (!unseekable).also { unseekable = true }
                        MediaPlayer.MEDIA_INFO_BUFFERING_START -> (!buffering).also { buffering = true }
                        MediaPlayer.MEDIA_INFO_BUFFERING_END -> buffering.also { buffering = false }
                        else -> false
                    }
                    if (prepared && changed) onTimelineChanged?.invoke()
                }
                false
            }
            mp.setOnSeekCompleteListener {
                if (gen == generation && prepared) onTimelineChanged?.invoke()
            }
            mp.setOnCompletionListener {
                if (gen != generation) return@setOnCompletionListener
                // A finished surah is not an error (empty message clears the
                // screen's playing state). A live stream "completing" means
                // the server dropped it — say so, and the screen reconnects
                // reconnects on the next server instead of going silently quiet.
                terminalStop()
                onError(if (radio) ListenCopy.RADIO_STOPPED else "")
            }
            mp.setOnErrorListener { _, _, _ ->
                if (gen == generation) {
                    terminalStop()
                    onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_PLAY_FAILED)
                }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            if (gen == generation) {
                terminalStop()
                onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_NO_INTERNET)
            } else {
                runCatching { mp.release() }
            }
        }
    }

    /**
     * A true pause (Muse, 22 Dec: the notification's middle button is «إيقاف مؤقت» and must not be a stop).
     * The instance and its position stay, so [resume] continues the same recitation where the listener left it.
     */
    fun pause() {
        if (!playing) return
        runCatching { player?.pause() }
        playing = false
    }

    /** Continue a paused track. False when there is nothing to resume: the player was released or the stream ended. */
    fun resume(): Boolean {
        if (!prepared) return false
        val mp = player ?: return false
        return runCatching {
            if (!mp.isPlaying) mp.start()
            playing = true
            true
        }.getOrDefault(false)
    }

    /**
     * A stop the playback reached on its own — ended, errored, timed out, lost focus. The
     * notification row goes with the sound here, in the player, instead of depending on
     * whichever screen lambda happens to still be alive to call the service stop. The plain
     * [stop] stays for switching tracks and for the service's own stop, where the row is
     * either reposted for the next track or removed by the service itself.
     */
    private fun terminalStop() {
        stop()
        ListenPlayback.clear()
        ListenPlayback.appContext?.let { ListenPlaybackService.stop(it) }
    }

    override fun stop() {
        requestedTitle = ""
        requestedRadio = false
        generation++
        playing = false
        prepared = false
        unseekable = false
        buffering = false
        cancelTimeout()
        abandonFocus()
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }

    private fun cancelTimeout() {
        timeout?.let { main.removeCallbacks(it) }
        timeout = null
    }

    /**
     * Follow radiojar's redirect by hand and upgrade the http edge URL back
     * to https. Any failure returns the original URL, so the player reports
     * the usual unavailable line rather than a new kind of silence.
     */
    private fun resolveRadioUrl(url: String): String {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)")
            }
            val location = conn.getHeaderField("Location") ?: return url
            when {
                location.startsWith("http://") -> "https://" + location.removePrefix("http://")
                location.startsWith("https://") -> location
                else -> url
            }
        } catch (e: Exception) {
            url
        } finally {
            conn?.disconnect()
        }
    }

    // Without audio focus the recitation talked over calls, alarms and other
    // apps, and nothing else ducked for it. Losing focus stops playback and
    // clears the screen through the same empty-message path as a finished
    // surah, so the button never claims to be playing when it is not.
    private fun requestFocus(gen: Int): Boolean {
        val ctx = appContext ?: return true
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            .setOnAudioFocusChangeListener { change ->
                if (gen != generation) return@setOnAudioFocusChangeListener
                if (change == AudioManager.AUDIOFOCUS_LOSS ||
                    change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                ) {
                    val notify = currentOnError
                    terminalStop()
                    notify?.invoke("")
                }
            }
            .build()
        focusRequest = request
        return runCatching { am.requestAudioFocus(request) }.getOrNull() ==
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonFocus() {
        val ctx = appContext ?: return
        val request = focusRequest ?: return
        focusRequest = null
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching { am.abandonAudioFocusRequest(request) }
    }

    private companion object {
        const val PREPARE_TIMEOUT_MS = 20_000L
    }
}
