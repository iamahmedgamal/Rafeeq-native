package eg.rafeeq.app.notif

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper

/**
 * Plays what the notifications sheet's «اسمع» buttons will actually alert with.
 *
 * There is no bundled adhan in this build: the prayer channels carry the phone's own notification sound, so
 * the preview plays exactly that. A system tone has no completion callback, so the preview stops itself.
 */
class SoundPreviews(private val ctx: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var tone: Ringtone? = null

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        try { tone?.stop() } catch (e: Exception) { }
        tone = null
    }

    /** Every prayer alerts with the same system tone now, so the prayer name does not change what is heard. */
    fun prayer(prayer: String, onEnd: () -> Unit): Boolean = try {
        stop()
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ring = uri?.let { RingtoneManager.getRingtone(ctx, it) }
        if (ring == null) false else {
            ring.play()
            tone = ring
            handler.postDelayed({ stop(); onEnd() }, PREVIEW_MS)
            true
        }
    } catch (e: Exception) {
        stop()
        false
    }

    companion object {
        const val PREVIEW_MS = 2500L
    }
}
