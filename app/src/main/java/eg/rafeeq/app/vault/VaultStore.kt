package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore

/** The document store. The web app keeps these in IndexedDB; the native implementation owns that job. */
interface VaultDocuments {
    fun list(): List<Map<String, Any?>>
    fun put(doc: Map<String, Any?>)
    fun delete(id: String)
    fun clear()

    /**
     * Replaces the whole store in one pass. Encrypting a vault rewrites every row at once, and going through [put]
     * would rewrite the backing file once per document - a hundred megabytes of images, forty times over. The
     * default keeps any other implementation compilable and honest about what it does.
     */
    fun replaceAll(rows: List<Map<String, Any?>>) {
        clear()
        for (row in rows) put(row)
    }
}

class MemoryVaultDocuments(initial: List<Map<String, Any?>> = emptyList()) : VaultDocuments {
    private val rows = initial.toMutableList()
    override fun list(): List<Map<String, Any?>> = rows.toList()
    override fun put(doc: Map<String, Any?>) {
        val id = Json.string(doc["id"]) ?: return
        rows.removeAll { Json.string(it["id"]) == id }
        rows.add(0, doc)
    }
    override fun delete(id: String) { rows.removeAll { Json.string(it["id"]) == id } }
    override fun clear() { rows.clear() }
    override fun replaceAll(rows: List<Map<String, Any?>>) {
        this.rows.clear()
        this.rows.addAll(rows)
    }
}

/**
 * Lock state in the same keys the web app used, so an imported store keeps its lock and its
 * wrong-PIN history: rfq_vault_v2 (meta), rfq_vault_pin (legacy hash), rfq_vault_attempts.
 */
class VaultLock(private val kv: KeyValueStore) {
    fun meta(): VaultMeta? = VaultMeta.from(Json.parse(kv.get(VaultCrypto.VAULT_META_KEY)))

    fun saveMeta(meta: VaultMeta) = kv.set(VaultCrypto.VAULT_META_KEY, Json.write(meta.toMap()))

    fun removeMeta() {
        kv.remove(VaultCrypto.VAULT_META_KEY)
        kv.remove(VaultCrypto.LEGACY_PIN_KEY)
        kv.remove(VaultCrypto.ATTEMPTS_KEY)
    }

    fun legacyHash(): String? = kv.get(VaultCrypto.LEGACY_PIN_KEY)?.trim('"')?.takeIf { it.isNotEmpty() }

    fun saveLegacyHash(hash: String?) {
        if (hash == null) kv.remove(VaultCrypto.LEGACY_PIN_KEY) else kv.set(VaultCrypto.LEGACY_PIN_KEY, Json.write(hash))
    }

    data class Attempts(val fails: Int, val lastFailMs: Long)

    fun attempts(): Attempts {
        val map = Json.asObject(Json.parse(kv.get(VaultCrypto.ATTEMPTS_KEY))) ?: return Attempts(0, 0)
        return Attempts(Json.number(map["fails"])?.toInt() ?: 0, Json.number(map["lastFail"])?.toLong() ?: 0)
    }

    fun saveAttempts(fails: Int, lastFailMs: Long) =
        kv.set(VaultCrypto.ATTEMPTS_KEY, Json.write(linkedMapOf("fails" to fails, "lastFail" to lastFailMs)))

    fun lockoutRemainingMs(nowMs: Long): Long {
        val a = attempts()
        return VaultCrypto.lockoutRemainingMs(a.fails, a.lastFailMs, nowMs)
    }
}
