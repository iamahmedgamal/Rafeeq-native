package eg.rafeeq.app.worship.ui

import android.media.AudioAttributes
import android.media.MediaPlayer

/**
 * The real [ListenPlayer]: one MediaPlayer streaming the surah MP3 or the
 * Cairo Quran radio. Before this existed the production screen fell back to
 * [SilentPlayer], so «تشغيل» changed the label and played nothing.
 *
 * A generation counter guards every callback: switching surah/server or
 * pressing stop invalidates the previous player's prepared/error events, so
 * a late callback can never flip the screen back to «playing».
 */
class MediaListenPlayer : ListenPlayer {
    private var player: MediaPlayer? = null
    private var generation = 0
    override var playing: Boolean = false
        private set

    override fun play(url: String, title: String, onError: (String) -> Unit, onPrepared: () -> Unit) {
        stop()
        val gen = ++generation
        val radio = url.contains("radiojar")
        val mp = MediaPlayer()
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
                playing = true
                it.start()
                onPrepared()
            }
            mp.setOnCompletionListener {
                if (gen != generation) return@setOnCompletionListener
                playing = false
                // Empty message: a finished surah is not an error; the screen
                // clears its playing state and shows no error line.
                onError("")
            }
            mp.setOnErrorListener { _, _, _ ->
                if (gen == generation) {
                    playing = false
                    onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_PLAY_FAILED)
                }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            if (gen == generation) {
                playing = false
                onError(if (radio) ListenCopy.RADIO_UNAVAILABLE else ListenCopy.SURAH_NO_INTERNET)
            }
            runCatching { mp.release() }
            if (player === mp) player = null
        }
    }

    override fun stop() {
        generation++
        playing = false
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }
}
