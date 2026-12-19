package eg.rafeeq.app.vault

import eg.rafeeq.app.storage.seal.LocalSeal
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The vault documents file exists but cannot be read as the document list it
 * is supposed to hold. This is deliberately not an empty vault: treating
 * corruption as "no documents" would let the next put/delete replace the
 * only local copy with a nearly empty file.
 */
class VaultDocumentsUnreadableException(cause: Throwable? = null) :
    IllegalStateException("Vault documents file is unreadable; refusing to treat it as empty", cause)

/**
 * Persistent VaultDocuments: one JSON file in the app's private storage (filesDir), rewritten atomically (temp file then rename).
 * A missing file reads as empty. An existing unreadable or malformed file
 * fails with [VaultDocumentsUnreadableException], and every mutation reads
 * first, so no mutation can overwrite that file as if the vault were empty.
 * Rows are the same maps the screen stores; newest first like MemoryVaultDocuments.
 * This is the native stand-in for the web app's IndexedDB store: it does not read an old IndexedDB (migration is device-only work).
 */
class FileVaultDocuments(
    private val file: File,
    /**
     * The device seal. When present the file is ciphertext on disk (the rows themselves were already
     * sealed with the vault PIN; this hides the ids, the dates and how many documents there are, and it
     * puts the file under the same key as the rest of the app's data). Null keeps the plain file, which
     * is what the tests and a device without a usable Keystore get.
     */
    private val seal: LocalSeal? = null,
) : VaultDocuments {
    private fun read(): MutableList<Map<String, Any?>> {
        if (!file.exists()) return mutableListOf()
        return try {
            if (!file.isFile) throw IOException("Vault documents path is not a file")
            val text = openText()
            val a = JSONArray(text)
            val out = ArrayList<Map<String, Any?>>(a.length())
            for (i in 0 until a.length()) {
                val row = a.optJSONObject(i)
                    ?: throw IllegalStateException("Vault document row $i is not an object")
                out.add(toMap(row))
            }
            out
        } catch (e: VaultDocumentsUnreadableException) {
            throw e
        } catch (e: Exception) {
            throw VaultDocumentsUnreadableException(e)
        }
    }

    /**
     * The file's bytes as text. A sealed file that will not open is [VaultDocumentsUnreadableException],
     * never an empty vault: the same rule this class already follows for a corrupt plain file, because
     * the next put/delete would otherwise replace it with a nearly empty one.
     */
    private fun openText(): String {
        val bytes = file.readBytes()
        val seal = seal ?: return String(bytes, Charsets.UTF_8)
        return when (val opened = seal.openBytes(bytes)) {
            is LocalSeal.Opened.Bytes -> String(opened.bytes, Charsets.UTF_8)
            // An empty file was never a valid document list; keep failing on it the way the plain path does.
            LocalSeal.Opened.Missing -> ""
            is LocalSeal.Opened.Unreadable -> throw VaultDocumentsUnreadableException(
                IllegalStateException("vault documents file did not open: ${opened.detail}")
            )
            else -> ""
        }
    }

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
        try {
            val plain = JSONArray().also { a -> rows.forEach { a.put(toJson(it)) } }
                .toString()
                .toByteArray(Charsets.UTF_8)
            val bytes = seal?.sealBytes(plain) ?: plain
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            // Never delete the current file to make room for the rename: a
            // failed rename must leave the last complete vault untouched.
            if (!tmp.renameTo(file)) throw IOException("Could not replace vault documents file")
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }
    private fun idOf(d: Map<String, Any?>) = d["id"]?.toString()

    @Synchronized override fun list(): List<Map<String, Any?>> = read()
    @Synchronized override fun put(doc: Map<String, Any?>) {
        val id = idOf(doc) ?: return
        val rows = read(); rows.removeAll { idOf(it) == id }; rows.add(0, doc); write(rows)
    }
    @Synchronized override fun delete(id: String) { val rows = read(); rows.removeAll { idOf(it) == id }; write(rows) }
    /**
     * The informed delete: the file could not be opened, and the person chose to drop it so a restore can
     * land. Deliberately does not read first — that is the whole point, and it is why only [VaultRecovery]
     * calls it, after the person confirmed.
     */
    @Synchronized override fun discardUnreadable(): Boolean {
        return !file.exists() || file.delete()
    }

    @Synchronized override fun clear() {
        // Clear is used by wholesale replace/rollback paths, not as an
        // informed "delete this corrupt file" action. Refuse to erase a
        // file we could not read; a readable vault can still be cleared.
        read()
        if (file.exists() && !file.delete()) throw IOException("Could not clear vault documents file")
    }
}
