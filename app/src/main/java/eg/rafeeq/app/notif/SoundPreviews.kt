package eg.rafeeq.app.notif

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import eg.rafeeq.app.R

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

    fun tone(toneId: String, onEnd: () -> Unit): Boolean {
        val res = NotifChannels.TONES.firstOrNull { it.first.first == toneId }?.second ?: return false
        return play(res, onEnd)
    }
}
