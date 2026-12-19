package eg.rafeeq.app.notif

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Recorded adhan audio, downloaded on first pick and kept on the device.
 *
 * The three .ogg recordings (about 4.5 MB together) are not bundled in the
 * APK — the snapshot push that builds this tree is text-only, so no binary
 * ever landed in res/raw and the picker hid every recording. They already
 * ship on the Rafeeq site under /audio/adhan/ (the web build's own files),
 * so picking a recording downloads it once into filesDir and every later
 * prayer plays the local file, offline included. The default stays the
 * voice announcement: nothing downloads, and no recording sounds, until
 * the user picks one.
 */
object AdhanAudioStore {
    private const val BASE = "https://rafeeq-eg.pages.dev/audio/adhan"
    private const val MIN_BYTES = 50_000L

    fun urlFor(rawName: String): String = "$BASE/$rawName.ogg"

    fun file(ctx: Context, rawName: String): File = File(File(ctx.filesDir, "adhan"), "$rawName.ogg")

    /** Downloaded and plausibly complete (the dua, the smallest, is about 278 KB). */
    fun isReady(ctx: Context, rawName: String): Boolean = file(ctx, rawName).length() > MIN_BYTES

    /** Bundled raw resource or downloaded file — either can play. */
    fun isAvailable(ctx: Context, rawName: String): Boolean =
        isReady(ctx, rawName) || isBundled(ctx, rawName)

    /** True when the recording ships inside the APK (res/raw), which needs no network at all. */
    fun isBundled(ctx: Context, rawName: String): Boolean =
        ctx.resources.getIdentifier(rawName, "raw", ctx.packageName) != 0

    /**
     * Whether [ensure] has to touch the network: never when the recording is in the APK or already on disk.
     *
     * This is the seam the test pins. The bug it fixes: ensure() only ever looked at the downloaded file, so a
     * recording sitting in res/raw still sent the app to the site, and the site's /audio/adhan/ path answers 404 -
     * so picking a full adhan failed with «تعذر تنزيل صوت الأذان» and, because saving the choice was gated on that
     * success, the choice was never stored at all. The recording was in the user's hands the whole time.
     */
    fun needsNetwork(isBundled: Boolean, isDownloaded: Boolean): Boolean = !isBundled && !isDownloaded

    /**
     * Downloads [rawName] if needed. Verifies the OggS magic so an HTML
     * error page can never be saved and scheduled as an adhan.
     */
    suspend fun ensure(ctx: Context, rawName: String): Boolean {
        // Bundled first: a recording inside the APK is ready now, offline, with nothing to download.
        if (!needsNetwork(isBundled(ctx, rawName), isReady(ctx, rawName))) return true
        return withContext(Dispatchers.IO) {
            val target = file(ctx, rawName)
            val tmp = File(target.parentFile, "$rawName.ogg.part")
            try {
                target.parentFile?.mkdirs()
                val conn = (URL(urlFor(rawName)).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    setRequestProperty("User-Agent", "Rafeeq/1.0 (+https://rafeeq-eg.pages.dev)")
                }
                try {
                    if (conn.responseCode !in 200..299) return@withContext false
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                } finally {
                    conn.disconnect()
                }
                val magic = ByteArray(4).also { buf -> tmp.inputStream().use { it.read(buf) } }
                if (tmp.length() <= MIN_BYTES || String(magic, Charsets.US_ASCII) != "OggS") {
                    tmp.delete()
                    return@withContext false
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target) && isReady(ctx, rawName)
            } catch (e: Exception) {
                runCatching { tmp.delete() }
                false
            }
        }
    }
}
