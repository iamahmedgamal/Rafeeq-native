package eg.rafeeq.app.notif

import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import androidx.core.content.FileProvider
import eg.rafeeq.app.R
import java.io.File

/**
 * The adhan recordings.
 *
 * They have shipped in res/raw since the second build of this tree and nothing ever played them: the prayer
 * channels were created without a sound, so the phone's own notification tone was what a person heard at every
 * prayer while the sheet offered «صوت». This is the one place that knows where they are.
 *
 * A channel sound has to be a content:// URI, and the process that plays it is not ours. So each recording is
 * copied once into the app's files directory and served by a small FileProvider of its own (`.adhan`), which is
 * exported and limited to that one directory: it hands out nothing but audio that already ships inside the APK.
 * The app's other provider serves shared exports and vault PDFs and stays unexported and separate - the two must
 * never be the same provider, or a path here would widen what that one gives away.
 *
 * Not the cache: the system may clear it, and a channel whose sound file has been cleared rings silent for ever.
 */
object AdhanSound {
    /**
     * Carried in the file name, so replacing a recording replaces the copy the system points at instead of leaving
     * it on the old bytes. Bump it with the files, and bump the channel ids in [NotifChannels] with it.
     */
    const val VERSION = "v1"
    const val DIR = "adhan"

    /** Prayer key to bundled recording. Spelled out rather than looked up by name, so a shrinker cannot drop them. */
    private val RAW = mapOf(
        "Fajr" to R.raw.prayer_fajr,
        "Dhuhr" to R.raw.prayer_dhuhr,
        "Asr" to R.raw.prayer_asr,
        "Maghrib" to R.raw.prayer_maghrib,
        "Isha" to R.raw.prayer_isha,
    )

    /** What a notification sound should sound like: a notification, not media, not an alarm clock. */
    val ATTRIBUTES: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /** The bundled recording for a prayer key, or null for one this build has no recording for. */
    fun rawId(prayer: String): Int? = RAW[prayer]

    fun fileName(prayer: String): String = "adhan_" + prayer.lowercase() + "_" + VERSION + ".mp3"

    private fun copy(ctx: Context, prayer: String): File = File(File(ctx.filesDir, DIR), fileName(prayer))

    /**
     * Copies the recording into app storage once and returns the URI both the channel and the preview can use.
     * Null when there is no recording for this prayer or the copy failed; the caller answers that by leaving the
     * channel on the phone's own tone rather than by going silent.
     */
    @Synchronized
    fun ensure(ctx: Context, prayer: String): Uri? = try {
        val raw = RAW[prayer] ?: return null
        val file = copy(ctx, prayer)
        if (!file.exists() || file.length() == 0L) {
            File(ctx.filesDir, DIR).mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            ctx.resources.openRawResource(raw).use { input ->
                tmp.outputStream().use { output -> input.copyTo(output) }
            }
            // Rename rather than write in place: a half-written mp3 as a channel sound is a prayer that rings silent.
            if (!tmp.renameTo(file)) { tmp.delete(); return null }
        }
        FileProvider.getUriForFile(ctx, ctx.packageName + ".adhan", file)
    } catch (e: Exception) {
        null
    }
}
