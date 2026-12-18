package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.i18n.VaultChrome
import javax.crypto.SecretKey

/** Plan limits the vault backup is checked against (src/utils/entitlements.js, schemaVersion 1). */
data class VaultPolicy(
    val freeDocuments: Int = 1,
    val proDocuments: Int = 40,
    val documentMiB: Int = 6,
    val vaultMiB: Int = 150
)

data class VaultRestoreResult(
    val ok: Boolean,
    val docs: List<Map<String, Any?>> = emptyList(),
    val meta: VaultMeta? = null,
    val key: SecretKey? = null,
    val error: String? = null,
    /** The file is readable but bigger than the plan allows, which is a different answer from "not valid". */
    val limitExceeded: Boolean = false
)

/**
 * Validation half of src/utils/vaultRestore.js: every reason a backup file is refused, with the legacy
 * wording. The transaction half (IndexedDB on the web) is storage work and lives behind a seam.
 */
object VaultRestore {
    const val JOURNAL_KEY = "rfq_vault_restore_v1"
    private val B64 = Regex("^[A-Za-z0-9+/]+={0,2}$")
    private val DATA_IMAGE = Regex("^data:image/(jpeg|png|webp|gif);base64,")
    private val DOC_FIELDS = listOf("cat", "title", "expiry", "front", "back")

    fun boxOK(box: VaultBox?): Boolean =
        box != null && B64.matches(box.iv) && B64.matches(box.ct) && box.iv.length == 16 && box.ct.length >= 24

    fun plainOK(row: Map<String, Any?>?): Boolean {
        if (row == null) return false
        val id = Json.string(row["id"]) ?: return false
        if (id.isEmpty() || id.length > 200) return false
        if (Json.number(row["createdAt"]) == null) return false
        for (field in DOC_FIELDS) {
            if (!row.containsKey(field)) continue
            val value = row[field]
            if (value != null && value !is String) return false
            if (field == "front" || field == "back") {
                if (value is String && value.isNotEmpty() && !DATA_IMAGE.containsMatchIn(value)) return false
            }
        }
        if (row.containsKey("images")) {
            val images = Json.asArray(row["images"]) ?: return false
            for (image in images) {
                val text = image as? String ?: return false
                if (!DATA_IMAGE.containsMatchIn(text)) return false
            }
        }
        return true
    }

    private fun utf8Size(row: Map<String, Any?>): Long = Json.write(row).toByteArray(Charsets.UTF_8).size.toLong()

    fun validateVaultBackup(value: Any?, policy: VaultPolicy = VaultPolicy(), isPro: Boolean = false, fileBytes: Long = 0, pin: String = ""): VaultRestoreResult {
        val root = Json.asObject(value) ?: return fail(VaultChrome.tr("ملف النسخة غير صالح أو خارج حدود الباقة."))
        val version = Json.number(root["v"])?.toInt()
        if (version != null && version != 1 && version != 2) return fail(VaultChrome.tr("ملف النسخة غير صالح أو خارج حدود الباقة."))
        val rawDocs = Json.asArray(root["docs"]) ?: return fail(VaultChrome.tr("ملف النسخة غير صالح أو خارج حدود الباقة."))
        val limit = if (isPro) policy.proDocuments else policy.freeDocuments
        // Two different facts, two different sentences: a file that is fine but larger than the plan is not corrupt.
        if (rawDocs.size > limit) return overLimit(VaultChrome.tr("النسخة فيها {count} مستند، وباقتك بتفتح {limit}.", mapOf("count" to rawDocs.size, "limit" to limit)))
        if (fileBytes > policy.vaultMiB.toLong() * 1048576L) return overLimit(VaultChrome.tr("حجم النسخة أكبر من حدود الباقة."))

        val meta = root["meta"]?.let { VaultMeta.from(it) }
        if (root["meta"] != null && meta == null) return fail(VaultChrome.tr("بيانات قفل النسخة غير صالحة."))
        if (meta != null) {
            val iterations = meta.iterations
            if (meta.v != 2) return fail(VaultChrome.tr("بيانات قفل النسخة غير صالحة."))
            if (!B64.matches(meta.salt) || meta.salt.length != 24) return fail(VaultChrome.tr("بيانات قفل النسخة غير صالحة."))
            if (iterations != null && (iterations < 1000 || iterations > 1000000)) return fail(VaultChrome.tr("بيانات قفل النسخة غير صالحة."))
            if (!boxOK(meta.verifier)) return fail(VaultChrome.tr("بيانات قفل النسخة غير صالحة."))
        }

        var key: SecretKey? = null
        if (meta != null) {
            key = VaultCrypto.openVault(pin, meta) ?: return fail(VaultChrome.tr("الرقم السري الأصلي للنسخة غير صحيح أو النسخة تالفة."))
        }

        val ids = LinkedHashSet<String>()
        val docs = ArrayList<Map<String, Any?>>(rawDocs.size)
        for (raw in rawDocs) {
            val row = Json.asObject(raw) ?: return fail(VaultChrome.tr("مستند مكرر أو غير صالح في النسخة."))
            val id = Json.string(row["id"])
            if (id.isNullOrEmpty() || ids.contains(id)) return fail(VaultChrome.tr("مستند مكرر أو غير صالح في النسخة."))
            if (Json.number(row["createdAt"]) == null) return fail(VaultChrome.tr("مستند مكرر أو غير صالح في النسخة."))
            if (utf8Size(row) > policy.documentMiB.toLong() * 1048576L) return fail(VaultChrome.tr("مستند مكرر أو غير صالح في النسخة."))
            ids.add(id)
            val enc = row["enc"]
            if (enc != null) {
                if (meta == null || !boxOK(VaultBox.from(enc))) return fail(VaultChrome.tr("مستند مشفر بدون قفل صالح."))
                val plain = try {
                    VaultCrypto.unsealDoc(key ?: return fail(VaultChrome.tr("مستند مشفر بدون قفل صالح.")), row)
                } catch (e: Exception) {
                    return fail(VaultChrome.tr("تعذر فك مستند في النسخة، لم يتم استيراد أي مستند."))
                }
                if (!plainOK(plain) || plain["id"] != row["id"] || plain["createdAt"] != row["createdAt"]) {
                    return fail(VaultChrome.tr("محتوى المستند أو هوية المستند غير صالحة."))
                }
                docs.add(plain)
            } else {
                if (!plainOK(row)) return fail(VaultChrome.tr("محتوى المستند غير صالح."))
                docs.add(row)
            }
        }
        return VaultRestoreResult(true, docs, meta, key)
    }

    private fun fail(message: String) = VaultRestoreResult(false, error = message)
    private fun overLimit(message: String) = VaultRestoreResult(false, error = message, limitExceeded = true)
}
