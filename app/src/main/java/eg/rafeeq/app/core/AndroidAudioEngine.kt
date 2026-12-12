package eg.rafeeq.app.core

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import eg.rafeeq.app.worship.AudioEngine
import eg.rafeeq.app.worship.AyahQueue

/**
 * The ayah player. One MediaPlayer at a time, prepared asynchronously so the tap does not block the
 * reader, and the mirror host tried when the first one fails. Everything is local: no download, the
 * stream is played from the CDN the way legacy's <audio> element did.
 */
class AndroidAudioEngine(private val context: Context) : AudioEngine {
    private companion object { const val LEGACY_OWNER = "legacy" }
    private var player: MediaPlayer? = null
    private val owner = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    override val playingOwner: kotlinx.coroutines.flow.StateFlow<String?> = owner
    private var onEndedCb: (() -> Unit)? = null
    private var onErrorCb: ((String) -> Unit)? = null
    @Volatile private var released = false

    override fun play(urls: List<String>, onEnded: () -> Unit, onError: (String) -> Unit): Boolean =
        playOwned(urls, LEGACY_OWNER, onEnded, onError)

    override fun playOwned(urls: List<String>, owner: String, onEnded: () -> Unit, onError: (String) -> Unit): Boolean {
        stop()
        this.owner.value = owner
        if (urls.isEmpty()) {
            onError(AyahQueue.PLAY_FAILED)
            return false
        }
        released = false
        onEndedCb = onEnded
        onErrorCb = onError
        return tryUrl(urls, 0)
    }

    private fun tryUrl(urls: List<String>, index: Int): Boolean {
        if (index >= urls.size) {
            onErrorCb?.invoke(AyahQueue.PLAY_FAILED)
            return false
        }
        val mp = MediaPlayer()
        player = mp
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .build()
        )
        mp.setOnPreparedListener { if (!released) it.start() }
        mp.setOnCompletionListener { if (!released) onEndedCb?.invoke() }
        mp.setOnErrorListener { _, _, _ ->
            runCatching { mp.release() }
            if (player === mp) player = null
            // The primary host refused: try the mirror before telling the user it failed.
            if (!released && tryUrl(urls, index + 1)) true else {
                if (!released) onErrorCb?.invoke(AyahQueue.PLAY_FAILED)
                true
            }
        }
        return try {
            mp.setDataSource(urls[index])
            mp.prepareAsync()
            true
        } catch (e: Exception) {
            runCatching { mp.release() }
            if (player === mp) player = null
            if (index + 1 < urls.size) tryUrl(urls, index + 1) else {
                onErrorCb?.invoke(AyahQueue.PLAY_FAILED)
                false
            }
        }
    }

    override fun pause() {
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
    }

    override fun stopOwned(owner: String) {
        // Only the screen that started this stream may end it. A reader closing behind the listen tab used to take
        // the tab's audio with it.
        if (this.owner.value == owner) stop()
    }

    override fun stop() {
        owner.value = null
        released = true
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }
}
