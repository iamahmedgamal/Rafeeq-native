package eg.rafeeq.app.storage

import android.content.Context
import android.content.SharedPreferences
import eg.rafeeq.app.storage.seal.LocalSeal
import eg.rafeeq.app.storage.seal.LocalSealProvider
import eg.rafeeq.app.storage.seal.SealHealth

/**
 * A sealed view of one preferences file, for the small stores that do not go through [PrefsStore]:
 * the widget snapshot, the saved product reports, the khatma reminder setup, the public month table.
 *
 * It exists so those files stop being the hole in the seal. They hold personal things — the place the
 * widget is set to, the reports a person wrote about a product, when their khatma reminder fires — and
 * they were readable in `/data/data/eg.rafeeq.app/shared_prefs` like everything else.
 *
 * Only strings are sealed, because only strings can carry a person's words and choices here; the ints
 * and longs in the same files are counters and timestamps and pass through untouched. `commit = true`
 * exists for the two callers whose write has to be on disk before the next line runs (the trip-reminder
 * claim, which must be visible before the notification is posted).
 */
class SealedPrefs(
    private val p: SharedPreferences,
    private val sealOf: () -> LocalSeal?,
) {

    /**
     * The marker that a write had to go to disk unsealed. It lives IN THE FILE, not in a field (main, 24 Dec): an
     * in-memory flag forgets everything when the process dies, so a write made while the key was unavailable and a
     * later launch that HAS the key would never know to repair it - the plaintext would sit there for the life of
     * the install. A flag key is cheap and survives exactly as long as the data it warns about.
     */
    private val plainFlag = "rfq_plain_pending"

    /** True when this file carries the unsealed-write marker. */
    fun hasPendingPlainText(): Boolean = p.getBoolean(plainFlag, false)

    /** The value, or [def] when nothing is stored (or what is stored cannot be opened). */
    fun getString(key: String, def: String): String = open(key) ?: def

    /** The value, or null when nothing is stored. */
    fun getStringOrNull(key: String): String? = open(key)

    private fun open(key: String): String? {
        // A key written as another type by an older version makes getString throw ClassCastException -
        // on the main thread, while the screen is being built, which is a crash on open, not a bad value.
        // Every read here is now a read that can fail without taking the app with it, and the key is
        // recorded in SealHealth so the shape of the problem is visible without a stack trace.
        val raw = runCatching { p.getString(key, null) }.getOrElse { t ->
            SealHealth.note(key)
            runCatching { android.util.Log.w("SealedPrefs", "unreadable key '$key'", t) }
            return null
        } ?: return null
        val seal = sealOf()
        if (seal == null) {
            if (raw.startsWith(LocalSeal.TEXT_PREFIX)) {
                SealHealth.note(key)
                return null
            }
            return raw
        }
        return when (val opened = seal.openText(raw)) {
            is LocalSeal.Opened.Value -> opened.text
            LocalSeal.Opened.Missing -> null
            is LocalSeal.Opened.Unreadable -> {
                SealHealth.note(key)
                null
            }
            else -> null
        }
    }

    /**
     * Writes a sealed value. A value already on disk that cannot be opened is copied aside first (see
     * [LOST_PREFIX]) instead of being replaced with nothing.
     */
    fun putString(key: String, value: String, commit: Boolean = false): Boolean {
        val seal = sealOf()
        if (seal == null) {
            // Locked out: keep the sealed bytes this write would cover, then write (see SealedKeyValueStore).
            // The write still happens - losing the person's data would be worse than a temporary plaintext value -
            // and the marker goes on disk so a later process, one that has the key, still knows to repair it.
            p.edit().putBoolean(plainFlag, true).apply()
            keepSealedWithoutKey(key)
            return write(key, value, commit)
        }
        keepWhatCannotBeOpened(key, seal)
        // Anything that had to be written while the key was unavailable is sealed now that it is here (main, 24
        // Dec): resealPlain had no caller at all, so a value written during a lock-out stayed in plaintext on disk
        // for the life of the install. One pass per process, on the first write that finds the key.
        if (hasPendingPlainText()) {
            runCatching { resealPlain() }
        }
        return write(key, seal.sealText(value), commit)
    }

    fun getLong(key: String, def: Long): Long = p.getLong(key, def)
    fun putLong(key: String, value: Long, commit: Boolean = false): Boolean = write(key, value, commit)
    fun getInt(key: String, def: Int): Int = p.getInt(key, def)
    fun putInt(key: String, value: Int, commit: Boolean = false): Boolean = write(key, value, commit)
    fun contains(key: String): Boolean = p.contains(key)
    // The file's own bookkeeping is not the caller's data: `rfq_plain_pending` is a Boolean and every
    // `rfq_lost:` entry is a rescue copy. Handing them out made any `getString` over keys() throw a
    // ClassCastException, and made a wipe or a sync treat a rescue copy as a live value (Gemini review, 24 Dec).
    fun keys(): Set<String> = p.all.keys.filterNot { it == plainFlag || it.startsWith(LOST_PREFIX) }.toSet()
    fun remove(key: String) { p.edit().remove(key).apply() }

    /** Every string value already in this file, sealed in place. Answers how many it rewrote. */
    @Synchronized
    fun resealPlain(): Int {
        val seal = sealOf() ?: return 0
        // One editor, one commit (Gemini review, 24 Dec): a separate apply per key could land on top of a value
        // another thread wrote while this pass was running, and the flag used to clear in an apply of its own -
        // so a pass that half finished could leave plaintext on disk with nothing saying so. The flag now clears
        // only if the same commit that carries the sealed values succeeded.
        val editor = p.edit()
        var rewritten = 0
        for ((key, value) in p.all) {
            if (key == plainFlag || key.startsWith(LOST_PREFIX)) continue
            val raw = value as? String ?: continue
            if (raw.isBlank() || seal.isSealedText(raw)) continue
            editor.putString(key, seal.sealText(raw))
            rewritten++
        }
        editor.putBoolean(plainFlag, false)
        return if (editor.commit()) rewritten else 0
    }

    private fun keepSealedWithoutKey(key: String) {
        val raw = p.getString(key, null) ?: return
        if (!raw.startsWith(LocalSeal.TEXT_PREFIX)) return
        if (!p.contains(LOST_PREFIX + key)) p.edit().putString(LOST_PREFIX + key, raw).apply()
        SealHealth.note(key)
    }

    private fun keepWhatCannotBeOpened(key: String, seal: LocalSeal) {
        val raw = p.getString(key, null) ?: return
        if (!seal.isSealedText(raw)) return
        // One unreadable key says nothing about this one. The old condition skipped the check entirely once
        // SealHealth had flagged anything, so every sealed key written afterwards was copied into rfq_lost: and
        // marked as lost - a good value filed as a casualty (Gemini review, 24 Dec).
        if (seal.openText(raw) !is LocalSeal.Opened.Unreadable) return
        if (!p.contains(LOST_PREFIX + key)) {
            p.edit().putString(LOST_PREFIX + key, raw).apply()
        }
        SealHealth.note(key)
    }

    private fun write(key: String, value: String, commit: Boolean): Boolean =
        p.edit().putString(key, value).let { if (commit) it.commit() else { it.apply(); true } }

    private fun write(key: String, value: Long, commit: Boolean): Boolean =
        p.edit().putLong(key, value).let { if (commit) it.commit() else { it.apply(); true } }

    private fun write(key: String, value: Int, commit: Boolean): Boolean =
        p.edit().putInt(key, value).let { if (commit) it.commit() else { it.apply(); true } }

    companion object {
        /** Where a value that could not be opened is kept when something writes over it. */
        const val LOST_PREFIX = "rfq_lost:"

        fun of(context: Context, name: String): SealedPrefs {
            val app = context.applicationContext
            return SealedPrefs(app.getSharedPreferences(name, Context.MODE_PRIVATE)) { LocalSealProvider.of(app) }
        }
    }
}
