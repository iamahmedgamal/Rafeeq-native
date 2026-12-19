package eg.rafeeq.app.storage.seal

import android.content.Context
import eg.rafeeq.app.core.CrashReports
import eg.rafeeq.app.storage.RawPrefsStore
import java.io.File

/**
 * Seals what was already on the device when the seal arrived.
 *
 * A store only seals what it writes, so a person who upgrades keeps every existing value as plain text
 * until that value happens to be rewritten — the expenses document may never be rewritten, and it is
 * the most personal file the app has. This sweep reads every string in the app's preferences files, seals
 * the plain ones in place, and does the same for the two files that hold user data: the vault's document
 * list and the crash reports.
 *
 * It runs once, off the main thread, at launch ([start]); a marker key in the store keeps later launches
 * from re-reading everything. Running it again is harmless anyway: a sealed value is skipped by one
 * string comparison.
 *
 * Nothing here is allowed to throw into the caller: a migration that crashes the app on a device with a
 * broken Keystore would be worse than the plain text it was replacing. Every file is handled on its own,
 * so one bad file cannot stop the rest.
 */
object SealMigration {

    /** Written once the sweep has finished, so a launch does not re-read every preference again. */
    const val MARKER = "rfq_seal_migrated_v1"

    /** The preferences files this app keeps personal data in. */
    val PREF_FILES = listOf(
        "rafeeq_local",     // expenses, goals, chats, worship log, trips, settings, vault lock
        "rafeeq_products",  // product reports the person wrote
        "rafeeq_widget",    // the prayer snapshot (place, times) and the card choice
        "rafeeq_widget_radio",  // the radio widget's state and its failure line
        "transport_prices",     // the transport price refresh stamp
        "rafeeq_daily_notifs",
        "hijri_months",     // public month table
        "datapacks",        // version counters
        "mushaf_pack",
        "rafeeq_trip_reminders_fired",
    )

    /** Files under filesDir that hold user data (the vault list is at the root, the crash reports in their folder). */
    const val VAULT_DOCS = "vault_docs.json"
    const val CRASH_DIR = "crash-reports"

    data class Report(
        val alreadyDone: Boolean = false,
        val prefsValuesSealed: Int = 0,
        val vaultSealed: Boolean = false,
        val crashReportsSealed: Int = 0,
    )

    @Volatile private var started = false

    /** Once per process, on a background thread: the launch path never waits for this. */
    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        Thread {
            runCatching { run(app) }
        }.apply { isDaemon = true; name = "rafeeq-seal-migration" }.start()
    }

    fun run(context: Context): Report {
        val seal = LocalSealProvider.of(context) ?: return Report(alreadyDone = false)
        val raw = RawPrefsStore(context.getSharedPreferences("rafeeq_local", Context.MODE_PRIVATE))
        if (raw.get(MARKER) != null) return Report(alreadyDone = true)

        var prefsSealed = 0
        for (name in PREF_FILES) {
            prefsSealed += runCatching { sealPrefsFile(context, name, seal) }.getOrDefault(0)
        }

        val vaultSealed = runCatching { SealSweep.sealFile(File(context.filesDir, VAULT_DOCS), seal) }.getOrDefault(false)
        val crashes = runCatching {
            val dir = File(context.filesDir, CRASH_DIR)
            (dir.listFiles() ?: emptyArray()).count { it.isFile && it.name.endsWith(".txt") && SealSweep.sealFile(it, seal) }
        }.getOrDefault(0)

        // The marker goes in through the raw store: it is written once and must be visible to the next
        // launch before anything else has had a chance to touch the sealed store.
        raw.set(MARKER, "1")
        return Report(false, prefsSealed, vaultSealed, crashes)
    }

    /**
     * Seals every plain string in one preferences file, in place, and answers how many it rewrote.
     * Values are read and written through the same `SharedPreferences` instance, so a value another
     * component writes at the same moment is sealed by that component's own write, not lost here.
     */
    fun sealPrefsFile(context: Context, name: String, seal: LocalSeal): Int {
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val plain = LinkedHashMap<String, Pair<String, String>>()
        for ((key, value) in prefs.all) {
            val text = value as? String ?: continue
            if (text.isBlank() || seal.isSealedText(text)) continue
            plain[key] = text to seal.sealText(text)
        }
        if (plain.isEmpty()) return 0
        var rewritten = 0
        val editor = prefs.edit()
        for ((key, pair) in plain) {
            // Only write when the value on disk is still the one that was read: the app is running while
            // this sweep happens, and a document saved in between must not be replaced with an older copy.
            if (prefs.getString(key, null) != pair.first) continue
            editor.putString(key, pair.second)
            rewritten++
        }
        if (rewritten == 0) return 0
        editor.commit()
        return rewritten
    }

    /** The crash-report folder is created by the crash handler; this only names it for the sweep. */
    fun crashDir(context: Context): File = File(context.filesDir, CrashReports.DIR_NAME)
}
