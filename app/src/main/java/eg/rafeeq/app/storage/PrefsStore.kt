package eg.rafeeq.app.storage

import android.content.Context
import android.content.SharedPreferences
import eg.rafeeq.app.storage.seal.LocalSealProvider
import eg.rafeeq.app.storage.seal.SealedKeyValueStore

/**
 * The app's key/value store over SharedPreferences, with every string value sealed on disk by
 * [SealedKeyValueStore] (AES-256-GCM under a key the Android Keystore wraps and never exports).
 *
 * The interface is unchanged on purpose. Every lane, widget, receiver and worker builds its own
 * `PrefsStore(context)` — that is the one seam they share — so putting the seal inside this class means
 * the encryption reaches all of them without touching a lane, and no caller can accidentally read a
 * sealed value as if it were plain.
 *
 * Non-string values (the debug-only ints in the same file, written straight through
 * `getSharedPreferences`) are left alone: they are not this store's to own, and they are not personal
 * data. [RawPrefsStore] is the unsealed view, used only by the migration and by the wrapped-key file.
 */
class PrefsStore(context: Context, name: String = "rafeeq_local") : KeyValueStore {

    private val app = context.applicationContext
    private val p = app.getSharedPreferences(name, Context.MODE_PRIVATE)

    private val sealed = SealedKeyValueStore(RawPrefsStore(p)) { LocalSealProvider.of(app) }

    override fun get(key: String): String? = sealed.get(key)
    override fun set(key: String, value: String) = sealed.set(key, value)
    override fun remove(key: String) = sealed.remove(key)
    override fun keys(): Set<String> = sealed.keys()
    override fun writeDurably(changes: Map<String, String?>): Boolean = sealed.writeDurably(changes)

    /** Values this process found sealed and could not open. Zero on a healthy device. */
    val unreadable: Int get() = sealed.unreadable

    /** Seals values written before the seal existed; see [SealedKeyValueStore.resealPlain]. */
    fun resealPlain(): Int = sealed.resealPlain()
}

/**
 * The same preferences file without the seal: what is actually on disk.
 *
 * Only two callers belong here — [eg.rafeeq.app.storage.seal.SealMigration], which has to see the raw
 * values to seal them, and the wrapped data key in [LocalSealProvider.KEY_PREFS], which cannot be sealed
 * by itself. Anywhere else this class would hand out plain text and quietly undo the feature.
 */
class RawPrefsStore(private val p: SharedPreferences) : KeyValueStore {
    override fun get(key: String): String? = p.getString(key, null)
    override fun set(key: String, value: String) { p.edit().putString(key, value).apply() }
    override fun remove(key: String) { p.edit().remove(key).apply() }
    override fun keys(): Set<String> = p.all.keys.toSet()
    override fun writeDurably(changes: Map<String, String?>): Boolean {
        val editor = p.edit()
        for ((key, value) in changes) if (value == null) editor.remove(key) else editor.putString(key, value)
        return editor.commit()
    }
}
