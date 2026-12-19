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
    val PREF_FILES = listOf(
        "rafeeq_local",
        "rafeeq_products",
        "rafeeq_widget",
        "rafeeq_widget_radio",  // the radio widget's state and its failure line
        "transport_prices",     // the transport price refresh stamp
        "rafeeq_daily_notifs",
        "hijri_months",
        "datapacks",
        "mushaf_pack",
        "rafeeq_trip_reminders_fired",
    )

    /** Files under filesDir that carry the seal's magic when sealed. */
    val FILE_NAMES = listOf("vault_docs.json")

    /** The pure check on one preferences file's values. */
    fun anySealedValue(values: Map<String, *>): Boolean =
        values.values.any { it is String && it.startsWith(LocalSeal.TEXT_PREFIX) }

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
        val crashDir = File(context.filesDir, "crash-reports")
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
