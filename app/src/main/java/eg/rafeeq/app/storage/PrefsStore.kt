package eg.rafeeq.app.storage

import android.content.Context

class PrefsStore(context: Context, name: String = "rafeeq_local") : KeyValueStore {
    private val p = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun get(key: String) = p.getString(key, null)
    override fun set(key: String, value: String) { p.edit().putString(key, value).apply() }
    override fun remove(key: String) { p.edit().remove(key).apply() }
    override fun keys(): Set<String> = p.all.keys.toSet()
}
