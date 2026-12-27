package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Vault encryption, ported from src/utils/vaultCrypto.js: AES-GCM with a key derived from the PIN by
 * PBKDF2-SHA256 (310000 iterations), a random 16-byte salt, and an encrypted check value instead of
 * a stored PIN. Byte-compatible with the web app, so an exported backup opens on both.
 */
object VaultCrypto {
    const val PBKDF2_ITERATIONS = 310000
    const val VERIFIER_TEXT = "rafeeq-vault-ok"
    const val VAULT_META_KEY = "rfq_vault_v2"
    const val LEGACY_PIN_KEY = "rfq_vault_pin"
    const val ATTEMPTS_KEY = "rfq_vault_attempts"
    const val IV_BYTES = 12
    const val SALT_BYTES = 16
    const val KEY_BITS = 256
    const val TAG_BITS = 128

    val SECRET_FIELDS = listOf("cat", "title", "expiry", "images", "front", "back")

    private val random = SecureRandom()

    fun toB64(bytes: ByteArray): String = Base64.getEncoder().encodeToString(bytes)
    fun fromB64(text: String): ByteArray = Base64.getDecoder().decode(text)

    fun randomSaltB64(): String = toB64(ByteArray(SALT_BYTES).also { random.nextBytes(it) })
    fun randomIv(): ByteArray = ByteArray(IV_BYTES).also { random.nextBytes(it) }

    fun deriveVaultKey(pin: String, saltB64: String, iterations: Int = PBKDF2_ITERATIONS): SecretKey {
        // The stored count is the one that made this vault's key: opening must use it exactly, or an
        // older vault (backups and web vaults carry their own count) stops opening on the phone while
        // the web still opens it. A tampered-down count does not hand anyone a weaker key - it hands
        // them a different one, and decryption fails. The floor lives in createVaultMeta instead.
        val spec = PBEKeySpec(pin.toCharArray(), fromB64(saltB64), iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    /** AES-GCM box. [iv] is only passed by the parity test, which needs a fixed IV to compare bytes with the web app. */
    fun encryptText(key: SecretKey, text: String, iv: ByteArray = randomIv()): VaultBox {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
        return VaultBox(toB64(iv), toB64(cipher.doFinal(text.toByteArray(Charsets.UTF_8))))
    }

    fun decryptText(key: SecretKey, box: VaultBox): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, fromB64(box.iv)))
        return String(cipher.doFinal(fromB64(box.ct)), Charsets.UTF_8)
    }

    fun createVaultMeta(pin: String, iterations: Int = PBKDF2_ITERATIONS, salt: String = randomSaltB64()): Pair<SecretKey, VaultMeta> {
        // A new vault is never created below the published count (web: vaultCrypto.js PBKDF2_ITERATIONS
        // = 310000), whatever a caller passes in.
        val safeIterations = maxOf(iterations, PBKDF2_ITERATIONS)
        val key = deriveVaultKey(pin, salt, safeIterations)
        return key to VaultMeta(v = 2, salt = salt, iterations = safeIterations, verifier = encryptText(key, "\"$VERIFIER_TEXT\""))
    }

    /** The key when the PIN is right, null when it is wrong (same as openVault). */
    /**
     * The three ways opening a vault can end. [openVault] collapsed the last two into null, so a vault that could not
     * be read at all was answered with «الرقم السري غير صحيح»: the app blamed the person's memory for its own failure.
     */
    sealed interface VaultOpen {
        data class Open(val key: SecretKey) : VaultOpen
        /** The verifier decrypted to the wrong text, or did not decrypt at all: the PIN is not the one for this vault. */
        object WrongPin : VaultOpen
        /** The vault's own document is not readable: bad base64, missing fields, an algorithm the device lacks. */
        data class Unreadable(val detail: String) : VaultOpen
    }

    fun open(pin: String, meta: VaultMeta): VaultOpen = try {
        val key = deriveVaultKey(pin, meta.salt, meta.iterations ?: PBKDF2_ITERATIONS)
        if (decryptText(key, meta.verifier).trim('"') == VERIFIER_TEXT) VaultOpen.Open(key) else VaultOpen.WrongPin
    } catch (e: javax.crypto.AEADBadTagException) {
        VaultOpen.WrongPin
    } catch (e: java.security.GeneralSecurityException) {
        // A wrong key fails the GCM tag, which is the branch above. Anything else here is the device or the document.
        VaultOpen.Unreadable(e.javaClass.simpleName)
    } catch (e: Exception) {
        VaultOpen.Unreadable(e.javaClass.simpleName)
    }

    fun openVault(pin: String, meta: VaultMeta): SecretKey? = try {
        val key = deriveVaultKey(pin, meta.salt, meta.iterations ?: PBKDF2_ITERATIONS)
        if (decryptText(key, meta.verifier).trim('"') == VERIFIER_TEXT) key else null
    } catch (e: Exception) { null }

    fun checkKey(key: SecretKey?, meta: VaultMeta): Boolean = try {
        key != null && decryptText(key, meta.verifier).trim('"') == VERIFIER_TEXT
    } catch (e: Exception) { false }

    /** A stored document is either plain {cat,title,expiry,images} or sealed {id,createdAt,enc}. */
    fun sealDoc(key: SecretKey, doc: Map<String, Any?>): Map<String, Any?> {
        if (doc["enc"] != null) return doc
        val secret = LinkedHashMap<String, Any?>()
        // Every non-envelope field belongs inside the ciphertext, including future fields.
        // A whitelist silently drops fields written by a newer web or mobile app.
        for ((field, value) in doc) if (field != "id" && field != "createdAt" && field != "enc") secret[field] = value
        val box = encryptText(key, Json.write(secret))
        return linkedMapOf("id" to doc["id"], "createdAt" to doc["createdAt"], "enc" to box.toMap())
    }

    fun unsealDoc(key: SecretKey, doc: Map<String, Any?>): Map<String, Any?> {
        val enc = doc["enc"] ?: return doc
        val box = requireNotNull(VaultBox.from(enc)) { "Invalid encrypted document" }
        val secret = requireNotNull(Json.asObject(Json.parseComplete(decryptText(key, box)))) { "Invalid encrypted document" }
        require("id" !in secret && "createdAt" !in secret && "enc" !in secret) { "Invalid encrypted document envelope" }
        val out = linkedMapOf<String, Any?>("id" to doc["id"], "createdAt" to doc["createdAt"])
        // Unknown outer metadata from a future envelope remains recoverable, and will be encrypted on reseal.
        for ((field, value) in doc) if (field != "id" && field != "createdAt" && field != "enc") out[field] = value
        out.putAll(secret)
        return out
    }

    /** Legacy web backups can carry two photos outside the newer images array. */
    fun documentImages(doc: Map<String, Any?>): List<String> {
        val current = Json.asArray(doc["images"]).orEmpty().mapNotNull { it as? String }.filter { it.isNotBlank() }
        val legacy = listOfNotNull(doc["front"] as? String, doc["back"] as? String)
            .filter { it.isNotBlank() && it !in current }.distinct()
        return current + legacy
    }

    /** Edit only the fields the editor owns; all other document data and identity survive. */
    fun editedDoc(original: Map<String, Any?>, cat: String, title: String, expiry: String?, images: List<String>): Map<String, Any?> =
        LinkedHashMap(original).apply {
            require(this["enc"] == null && Json.string(this["id"]) != null)
            put("cat", cat); put("title", title); put("expiry", expiry)
            // Do not add an empty modern array that could mask legacy front/back in an older web reader.
            if (images.isNotEmpty() || containsKey("images")) put("images", images)
        }

    /** Wrong-PIN throttling: 5 free tries, then 30s, 60s, 120s... capped at an hour. */
    fun lockoutRemainingMs(fails: Int, lastFailMs: Long, nowMs: Long): Long {
        if (fails < 5) return 0
        var wait = 30000L
        repeat(fails - 5) { wait = if (wait > 1800000L) 3600000L else wait * 2 }
        wait = minOf(3600000L, wait)
        return maxOf(0L, lastFailMs + wait - nowMs)
    }

    /** Legacy v1 check: unsalted SHA-256 of the trimmed PIN, lowercase hex. Used once, to migrate. */
    fun legacyPinHash(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.trim().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    fun escapeHtml(value: String?): String = buildString {
        for (ch in value.orEmpty()) when (ch) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(ch)
        }
    }
}

data class VaultBox(val iv: String, val ct: String) {
    fun toMap(): Map<String, Any?> = linkedMapOf("iv" to iv, "ct" to ct)
    companion object {
        fun from(value: Any?): VaultBox? {
            val map = Json.asObject(value) ?: return null
            val iv = Json.string(map["iv"]) ?: return null
            val ct = Json.string(map["ct"]) ?: return null
            return VaultBox(iv, ct)
        }
    }
}

data class VaultMeta(val v: Int = 2, val salt: String, val iterations: Int? = VaultCrypto.PBKDF2_ITERATIONS, val verifier: VaultBox) {
    fun toMap(): Map<String, Any?> = linkedMapOf("v" to v, "salt" to salt, "iterations" to iterations, "verifier" to verifier.toMap())
    companion object {
        fun from(value: Any?): VaultMeta? {
            val map = Json.asObject(value) ?: return null
            val salt = Json.string(map["salt"]) ?: return null
            val verifier = VaultBox.from(map["verifier"]) ?: return null
            return VaultMeta(Json.number(map["v"])?.toInt() ?: 2, salt, Json.number(map["iterations"])?.toInt(), verifier)
        }
    }
}
