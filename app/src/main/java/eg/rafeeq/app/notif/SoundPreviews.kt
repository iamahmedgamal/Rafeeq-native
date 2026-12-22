package eg.rafeeq.app.notif

import android.content.Context
import android.media.Ringtone
import android.os.Handler
import android.os.Looper

/**
 * Plays what the notifications sheet's «اسمع» buttons will actually alert with.
 *
 * The prayer channels carry Ahmed's per-prayer voice announcement
 * (res/raw/prayer_<prayer>.mp3), so the preview plays that same file for the
 * named prayer — what is previewed is what the notification will sound like.
 *
 * A recorded adhan plays only when its file is actually bundled in this build: the raw-resource lookup returns 0
 * when it is absent, and the preview reports that rather than claiming a missing file. The preview is cut to 10
 * seconds, like the React AdhanPicker, with a stop control on the row.
 */
class SoundPreviews(private val ctx: Context) {
    init {
        // One player only: the listen/adhan start stops a preview through the registry.
        eg.rafeeq.app.worship.ui.ListenPlayback.registerExternalStopper(this) { stop() }
    }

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

    /** Plays the named prayer's own voice announcement (the notification sound itself). */
    fun prayer(prayer: String, onEnd: () -> Unit): Boolean = try {
        // A preview is a second play: it stops the radio/surah and removes its row first.
        eg.rafeeq.app.worship.ui.ListenPlayback.stopAll()
        eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal(except = this)
        stop()
        val resId = ctx.resources.getIdentifier(NotifChannels.rawNameForPrayer(prayer), "raw", ctx.packageName)
        if (resId == 0) false else {
            val player = android.media.MediaPlayer.create(ctx, resId)
            if (player == null) false else {
                media = player
                player.setOnCompletionListener { stop(); onEnd() }
                player.start()
                handler.postDelayed({ stop(); onEnd() }, PREVIEW_MS + 1500L)
                true
            }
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
            eg.rafeeq.app.worship.ui.ListenPlayback.stopAll()
            eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal(except = this)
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

