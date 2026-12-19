package eg.rafeeq.app.storage.seal

import android.content.Context
import java.io.File

/**
 * "Is there sealed data on this device?" — asked only when the wrapped data key is missing.
 *
 * The dangerous case this exists for: the Keystore key (or the preferences file that holds the wrapped
 * data key) is gone, but the sealed values are still on disk. Without this check the provider would make a
 * fresh key and call it a first run: the app would look empty, and the first save would write over data
 * that was only unreadable, not lost.
 *
 * So before a new key is made, the provider looks for the seal's own marks: the `rfq1:` prefix in the
 * preferences the app writes, and the `RFQS1` magic on the files. Finding one means the device is
 * **locked out**, not new: no key is created, every sealed value reads as unreadable (counted, and shown
 * once in «حسابي»), and a write never destroys what it cannot read.
 */
object SealPresence {

    /** The preferences files that can hold sealed strings. */
    /** The same list the sweep uses; one home for it is the point (see [SealedPrefsFiles]). */
    val PREF_FILES: List<String> = SealedPrefsFiles.ALL

    /** Files under filesDir that carry the seal's magic when sealed. */
    val FILE_NAMES = listOf("vault_docs.json")

    /**
     * The pure check on one preferences file's values.
     *
     * A value kept aside under `rfq_lost:` is a copy of something this device could not open, not data the
     * app still holds: counting it here would keep a locked-out device locked out forever, because the copy
     * is sealed and the app never makes a new key while any sealed value is on disk. The copies stay on disk
     * (nothing is written over unreadable data) but they no longer answer this question.
     */
    fun anySealedValue(values: Map<String, *>): Boolean =
        values.any { (key, value) ->
            !key.startsWith(SealedKeyValueStore.LOST_PREFIX) && value is String && value.startsWith(LocalSeal.TEXT_PREFIX)
        }

    /** The pure check on one file's bytes. */
    fun anySealedBytes(bytes: ByteArray?): Boolean = LocalSeal.looksSealed(bytes)

    fun hasSealedData(context: Context): Boolean {
        for (name in PREF_FILES) {
            val prefs = runCatching { context.getSharedPreferences(name, Context.MODE_PRIVATE) }.getOrNull() ?: continue
            if (anySealedValue(prefs.all)) return true
        }
        for (name in FILE_NAMES) {
            val file = File(context.filesDir, name)
            if (!file.isFile) continue
            // Only the header matters: the magic is the first five bytes.
            val head = runCatching {
                file.inputStream().use { input ->
                    val buffer = ByteArray(LocalSeal.MAGIC.size + LocalSeal.IV_BYTES + 1)
                    val read = input.read(buffer)
                    if (read > 0) buffer.copyOf(read) else ByteArray(0)
                }
            }.getOrNull() ?: continue
            if (anySealedBytes(head)) return true
        }
        // The one name for the folder: CrashReports owns it, and a copy here would go stale silently.
        val crashDir = File(context.filesDir, eg.rafeeq.app.core.CrashReports.DIR_NAME)
        val crash = crashDir.listFiles()?.firstOrNull { it.isFile && it.name.endsWith(".txt") } ?: return false
        val head = runCatching {
            crash.inputStream().use { input ->
                val buffer = ByteArray(LocalSeal.MAGIC.size + LocalSeal.IV_BYTES + 1)
                val read = input.read(buffer)
                if (read > 0) buffer.copyOf(read) else ByteArray(0)
            }
        }.getOrNull() ?: return false
        return anySealedBytes(head)
    }
}
