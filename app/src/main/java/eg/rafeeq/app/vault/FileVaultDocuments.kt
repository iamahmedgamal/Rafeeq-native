package eg.rafeeq.app.vault

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Persistent VaultDocuments: one JSON file in the app's private storage (filesDir), rewritten atomically (temp file then rename).
 * A missing or unreadable file reads as empty. Rows are the same maps the screen stores; newest first like MemoryVaultDocuments.
 * This is the native stand-in for the web app's IndexedDB store: it does not read an old IndexedDB (migration is device-only work).
 */
class FileVaultDocuments(private val file: File) : VaultDocuments {
    private fun read(): MutableList<Map<String, Any?>> = try {
        if (!file.exists()) mutableListOf() else {
            val a = JSONArray(file.readText())
            val out = ArrayList<Map<String, Any?>>()
            for (i in 0 until a.length()) a.optJSONObject(i)?.let { out.add(toMap(it)) }
            out
        }
    } catch (e: Exception) { mutableListOf() }

    private fun toMap(o: JSONObject): Map<String, Any?> {
        val m = LinkedHashMap<String, Any?>()
        for (k in o.keys()) m[k] = fromJson(o.get(k))
        return m
    }
    private fun fromJson(v: Any?): Any? = when (v) {
        JSONObject.NULL -> null
        is JSONObject -> toMap(v)
        is JSONArray -> (0 until v.length()).map { fromJson(v.get(it)) }
        is Int -> v.toDouble()
        is Long -> v.toDouble()
        else -> v
    }
    private fun toJson(v: Any?): Any? = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().also { o -> v.forEach { (k, x) -> o.put(k.toString(), toJson(x)) } }
        is Iterable<*> -> JSONArray().also { a -> v.forEach { a.put(toJson(it)) } }
        else -> v
    }
    private fun write(rows: List<Map<String, Any?>>) {
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(JSONArray().also { a -> rows.forEach { a.put(toJson(it)) } }.toString())
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }
    private fun idOf(d: Map<String, Any?>) = d["id"]?.toString()

    @Synchronized override fun list(): List<Map<String, Any?>> = read()
    @Synchronized override fun put(doc: Map<String, Any?>) {
        val id = idOf(doc) ?: return
        val rows = read(); rows.removeAll { idOf(it) == id }; rows.add(0, doc); write(rows)
    }
    @Synchronized override fun delete(id: String) { val rows = read(); rows.removeAll { idOf(it) == id }; write(rows) }
    @Synchronized override fun clear() { file.delete() }
    @Synchronized override fun replaceAll(rows: List<Map<String, Any?>>) {
        if (rows.isEmpty()) file.delete() else write(rows)
    }
}
