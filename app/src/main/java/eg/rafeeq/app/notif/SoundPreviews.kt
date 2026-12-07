package eg.rafeeq.app.notif

import android.content.Context
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper

/**
 * Plays what the notifications sheet's «اسمع» buttons will actually alert with.
 *
 * That is the prayer's own recording, the same bytes the channel plays. A preview that played something other than
 * the notification - the system tone, as it used to - is its own small lie about what the button does.
 */
class SoundPreviews(private val ctx: Context) {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        val mp = player
        player = null
        try { mp?.stop() } catch (e: Exception) { }
        try { mp?.release() } catch (e: Exception) { }
    }

    /**
     * Every prayer has its own line naming it. The sheet has one preview for the whole alert style, so it plays
     * Fajr's, which is the shortest way to hear what a prayer alert is.
     */
    fun prayer(prayer: String, onEnd: () -> Unit): Boolean = try {
        stop()
        val raw = AdhanSound.rawId(prayer) ?: AdhanSound.rawId("Fajr")
        val mp = if (raw == null) null else MediaPlayer.create(ctx, raw)
        if (mp == null) {
            onEnd()
            false
        } else {
            player = mp
            mp.setOnCompletionListener { stop(); onEnd() }
            mp.setOnErrorListener { _, _, _ -> stop(); onEnd(); true }
            mp.start()
            // The recordings run about three seconds. This is the guard for one that never reports completion, so a
            // decoder stuck on a bad file cannot leave the button reading «إيقاف» for ever.
            handler.postDelayed({ stop(); onEnd() }, PREVIEW_MS)
            true
        }
    } catch (e: Exception) {
        stop()
        false
    }

    companion object {
        /** Longer than any recording, short enough to be a preview rather than a playback. */
        const val PREVIEW_MS = 6000L
    }
}
