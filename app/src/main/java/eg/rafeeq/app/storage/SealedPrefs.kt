package eg.rafeeq.app.storage

import android.content.Context
import android.content.SharedPreferences
import eg.rafeeq.app.storage.seal.LocalSeal
import eg.rafeeq.app.storage.seal.LocalSealProvider

/**
 * A sealed view of one preferences file, for the small stores that do not go through [PrefsStore]:
 * the widget snapshot, the saved product reports, the khatma reminder setup.
 *
 * It exists so those files stop being the hole in the seal. They hold personal things — the place the
 * widget is set to, the reports a person wrote about a product, when their khatma reminder fires — and
 * they were readable in `/data/data/eg.rafeeq.app/shared_prefs` like everything else.
 *
 * Only strings are sealed, because only strings can carry a person's words and choices here; the ints
 * and longs in the same files are counters and timestamps and pass through untouched. A caller that
 * needs the raw file uses `context.getSharedPreferences` directly and takes on that risk knowingly.
 */
class SealedPrefs(
    private val p: SharedPreferences,
    private val sealOf: () -> LocalSeal?,
) {

    /** The value, or [def] when nothing is stored (or what is stored cannot be opened). */
    fun getString(key: String, def: String): String = open(key) ?: def

    /** The value, or null when nothing is stored. */
    fun getStringOrNull(key: String): String? = open(key)

    private fun open(key: String): String? {
        val raw = p.getString(key, null) ?: return null
        val seal = sealOf()
        if (seal == null) return if (raw.startsWith(LocalSeal.TEXT_PREFIX)) null else raw
        return when (val opened = seal.openText(raw)) {
            is LocalSeal.Opened.Value -> opened.text
            LocalSeal.Opened.Missing -> null
            is LocalSeal.Opened.Unreadable -> null
            else -> null
        }
    }

    fun putString(key: String, value: String) {
        val seal = sealOf()
        p.edit().putString(key, seal?.sealText(value) ?: value).apply()
    }

    fun getLong(key: String, def: Long): Long = p.getLong(key, def)
    fun putLong(key: String, value: Long) { p.edit().putLong(key, value).apply() }
    fun getInt(key: String, def: Int): Int = p.getInt(key, def)
    fun putInt(key: String, value: Int) { p.edit().putInt(key, value).apply() }
    fun contains(key: String): Boolean = p.contains(key)
    fun remove(key: String) { p.edit().remove(key).apply() }

    /** Every string value already in this file, sealed in place. Answers how many it rewrote. */
    fun resealPlain(): Int {
        val seal = sealOf() ?: return 0
        var rewritten = 0
        for ((key, value) in p.all) {
            val raw = value as? String ?: continue
            if (raw.isBlank() || seal.isSealedText(raw)) continue
            p.edit().putString(key, seal.sealText(raw)).apply()
            rewritten++
        }
        return rewritten
    }

    companion object {
        fun of(context: Context, name: String): SealedPrefs {
            val app = context.applicationContext
            return SealedPrefs(app.getSharedPreferences(name, Context.MODE_PRIVATE)) { LocalSealProvider.of(app) }
        }
    }
}
