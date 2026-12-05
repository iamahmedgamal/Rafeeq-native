package eg.rafeeq.app.notif

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import eg.rafeeq.app.R
import java.io.File

/** Plays the bundled prayer and tone mp3s for the notifications sheet's «اسمع» buttons. */
class SoundPreviews(private val ctx: Context) {
    private var player: MediaPlayer? = null

    fun stop() {
        try { player?.stop() } catch (e: Exception) { }
        try { player?.release() } catch (e: Exception) { }
        player = null
    }

    private fun play(res: Int, onEnd: () -> Unit): Boolean = try {
        stop()
        val mp = MediaPlayer()
        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        ctx.resources.openRawResourceFd(res).use { fd ->
            mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            mp.setOnCompletionListener { stop(); onEnd() }
            mp.prepare(); mp.start()
        }
        player = mp
        true
    } catch (e: Exception) { stop(); false }

    fun prayer(prayer: String, onEnd: () -> Unit): Boolean {
        val res = NotifChannels.PRAYERS.firstOrNull { it.first.first == prayer }?.second ?: R.raw.prayer_fajr
        return play(res, onEnd)
    }

    /** A file from the cache: the downloaded adhan. */
    fun file(f: File, onEnd: () -> Unit): Boolean = playUrl(f.toURI().toString(), onEnd)

    /** A source url, for the first play before anything has been cached. */
    fun url(u: String, onEnd: () -> Unit): Boolean = playUrl(u, onEnd)

    private fun playUrl(u: String, onEnd: () -> Unit): Boolean = try {
        stop()
        val mp = MediaPlayer()
        mp.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        mp.setDataSource(u)
        mp.setOnPreparedListener { it.start() }
        mp.setOnCompletionListener { stop(); onEnd() }
        mp.setOnErrorListener { _, _, _ -> stop(); onEnd(); true }
        mp.prepareAsync()
        player = mp
        true
    } catch (e: Exception) { stop(); false }

    fun tone(toneId: String, onEnd: () -> Unit): Boolean {
        val res = NotifChannels.TONES.firstOrNull { it.first.first == toneId }?.second ?: return false
        return play(res, onEnd)
    }
}
