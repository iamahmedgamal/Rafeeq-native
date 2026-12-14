package eg.rafeeq.app.notif

import android.content.Context
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper

/**
 * Plays what the notifications sheet's «اسمع» buttons will actually alert with.
 *
 * The prayer channels carry the phone's own notification sound, so the voice-announcement preview plays exactly
 * that. A system tone has no completion callback, so the preview stops itself.
 *
 * A recorded adhan plays only when its file is actually bundled in this build: the raw-resource lookup returns 0
 * when it is absent, and the preview reports that rather than claiming a missing file. The preview is cut to 10
 * seconds, like the React AdhanPicker, with a stop control on the row.
 */
class SoundPreviews(private val ctx: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var tone: Ringtone? = null
    private var media: android.media.MediaPlayer? = null

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        try { tone?.stop() } catch (e: Exception) { }
        tone = null
        try { media?.stop() } catch (e: Exception) { }
        try { media?.release() } catch (e: Exception) { }
        media = null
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

    /**
     * A 10-second preview of one recorded adhan sound, by its bundled raw-resource name (without the extension).
     * Returns false — and plays nothing — when the recording is not bundled in this build.
     */
    fun recorded(rawName: String, onEnd: () -> Unit): Boolean {
        return try {
            stop()
            val resId = ctx.resources.getIdentifier(rawName, "raw", ctx.packageName)
            val player = when {
                AdhanAudioStore.isReady(ctx, rawName) -> android.media.MediaPlayer().apply {
                    setDataSource(AdhanAudioStore.file(ctx, rawName).absolutePath)
                    prepare()
                }
                resId != 0 -> android.media.MediaPlayer.create(ctx, resId) ?: return false
                else -> return false
            }
            media = player
            player.setOnCompletionListener { stop(); onEnd() }
            player.start()
            handler.postDelayed({ stop(); onEnd() }, PREVIEW_ADHAN_MS)
            true
        } catch (e: Exception) {
            stop()
            false
        }
    }

    companion object {
        const val PREVIEW_MS = 2500L
        /** The React AdhanPicker cuts a recording's preview to 10 seconds, with a stop control. */
        const val PREVIEW_ADHAN_MS = 10_000L
    }
}

