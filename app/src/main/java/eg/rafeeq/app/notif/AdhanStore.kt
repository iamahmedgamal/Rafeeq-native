package eg.rafeeq.app.notif

import android.content.Context
import eg.rafeeq.app.worship.Adhan
import eg.rafeeq.app.worship.AdhanCache
import eg.rafeeq.app.worship.Muezzin
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Fetches the opt-in adhan once and keeps it in the cache directory. Off the main thread, with the partial file
 * handling in [AdhanCache] so a half download can never be played as if it were whole.
 */
class AdhanStore(private val ctx: Context) {
    private val io = Executors.newSingleThreadExecutor()

    private val dir: File get() = File(ctx.cacheDir, "adhan").apply { mkdirs() }

    fun cached(muezzin: Muezzin = Adhan.RECORDING): Boolean = AdhanCache.cached(dir, muezzin)

    fun path(muezzin: Muezzin = Adhan.RECORDING): File = AdhanCache.file(dir, muezzin)

    /** Downloads if needed, then hands back the file (null when the network refused). Always off the main thread. */
    fun ensure(onDone: (File?) -> Unit) {
        io.execute {
            val file = AdhanCache.ensure(dir, Adhan.RECORDING) { url, target -> fetch(url, target) }
            android.os.Handler(android.os.Looper.getMainLooper()).post { onDone(file) }
        }
    }

    private fun fetch(url: String, target: File): Boolean = try {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Rafeeq/1.0 (Android; adhan cache)")
        }
        conn.inputStream.use { input -> target.outputStream().use { out -> input.copyTo(out) } }
        conn.disconnect()
        target.length() > 0
    } catch (e: Exception) {
        false
    }
}
