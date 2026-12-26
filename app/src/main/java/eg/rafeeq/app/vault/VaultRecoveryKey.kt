package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * The material that lets a vault open again after the PIN is forgotten.
 *
 * Why this exists: the vault key is `PBKDF2(PIN, salt, 310000)`. Nothing else on the phone or in the account
 * can produce it, so a forgotten PIN is permanent loss today — the app says so itself («مفيش زرار إعادة
 * تعيين», VaultChrome). A recovery path cannot invent the key back. The only way is to have kept a copy of
 * it, sealed under something the person can still obtain. This object is that copy, and the whole mechanism:
 *
 * ```
 * wrap = AES-256-GCM(key = KEK, plaintext = the vault key)
 * ```
 *
 * Two kinds of KEK, and the difference is the promise the vault makes:
 *
 * - [SOURCE_ACCOUNT]: KEK = PBKDF2(the account's uid, per-vault salt). The wrap travels in the person's own
 *   sync documents, which only their account can read (`firestore.rules`: isOwner). Recovery = sign in as
 *   that account, prove the account's email with a code, and the vault key comes back. The cost is stated
 *   plainly: with this on, the Google account is a second key to the vault. Anyone who gets into the account
 *   (and can read the vault's ciphertext, e.g. the Drive backup) can open it. The email code gates someone
 *   holding an unlocked phone; it does not gate an account takeover.
 * - [SOURCE_PHRASE]: KEK = PBKDF2(a phrase the app shows once and the person keeps, per-vault salt). No
 *   account, no server, no email: the vault stays zero-knowledge, and the phrase becomes the second key.
 *   Lose the phrase and nothing changes — the vault is exactly as recoverable as it is today.
 *
 * The wrap records which kind it is, so one build can carry both without guessing.
 */
object VaultRecoveryKey {
    const val VERSION = 1
    const val SOURCE_ACCOUNT = "account"
    const val SOURCE_PHRASE = "phrase"

    /**
     * The answer to a security question (Ahmed, 24 Dec). Its own source name, not a reuse of [SOURCE_PHRASE]:
     * the phrase is a generated string this app alphabet-restricts, an answer is whatever the person typed, and
     * the two must never be normalised into each other — a wrap written under one and read under the other would
     * report [WrongKey] on a correct answer.
     */
    const val SOURCE_ANSWER = "answer"

    /** PBKDF2 cost per kind. The account KEK is computed once per recovery; the phrase one on setup too. */
    const val ACCOUNT_ITERATIONS = 120_000
    const val PHRASE_ITERATIONS = 310_000

    const val SALT_BYTES = 16
    const val IV_BYTES = 12
    const val TAG_BITS = 128
    const val KEY_BITS = 256

    const val PHRASE_GROUPS = 6
    const val PHRASE_GROUP_CHARS = 5

    /** No I, O, 0 or 1: a phrase read off paper must not fail on a look-alike character. */
    const val PHRASE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val random = SecureRandom()

    fun newSaltB64(): String =
        VaultCrypto.toB64(ByteArray(SALT_BYTES).also { random.nextBytes(it) })

    fun newIv(): ByteArray = ByteArray(IV_BYTES).also { random.nextBytes(it) }

    /** 6 groups of 5 characters: 150 bits, short enough to write down, long enough not to be guessed. */
    fun generatePhrase(): String {
        val out = StringBuilder()
        repeat(PHRASE_GROUPS) { group ->
            if (group > 0) out.append('-')
            repeat(PHRASE_GROUP_CHARS) {
                out.append(PHRASE_ALPHABET[random.nextInt(PHRASE_ALPHABET.length)])
            }
        }
        return out.toString()
    }

    /**
     * The phrase as it is fed to PBKDF2: letters upper-cased, everything that is not a phrase character
     * dropped, then regrouped. `abcde fghjk`, `ABCDE-FGHJK` and `ABCDEFGHJK` are the same phrase — a person
     * copying it off paper cannot break their own recovery by adding or dropping a dash.
     */
    fun normalizePhrase(text: String): String {
        val letters = text.uppercase().filter { ch ->
            PHRASE_ALPHABET.indexOf(ch) >= 0 || ch in '0'..'9'
        }.map { ch -> if (ch == '0') 'O' else ch }.filter { PHRASE_ALPHABET.indexOf(it) >= 0 }
        val out = StringBuilder()
        for ((index, ch) in letters.withIndex()) {
            if (index > 0 && index % PHRASE_GROUP_CHARS == 0) out.append('-')
            out.append(ch)
        }
        return out.toString()
    }

    fun phraseLooksComplete(text: String): Boolean =
        normalizePhrase(text).replace("-", "").length == PHRASE_GROUPS * PHRASE_GROUP_CHARS

    /** KEK for [SOURCE_ACCOUNT]. [uid] is the Firebase account id, which is what the wrap belongs to. */
    fun kekForAccount(uid: String, saltB64: String): SecretKey =
        derive(uid, saltB64, ACCOUNT_ITERATIONS)

    /** KEK for [SOURCE_PHRASE]. */
    fun kekForPhrase(phrase: String, saltB64: String): SecretKey =
        derive(normalizePhrase(phrase), saltB64, PHRASE_ITERATIONS)

    /** KEK for [SOURCE_ANSWER]: the person's own answer, in the one shape [VaultAnswer.normalize] gives it. */
    fun kekForAnswer(answer: String, saltB64: String): SecretKey =
        derive(VaultAnswer.normalize(answer), saltB64, PHRASE_ITERATIONS)

    /** The KEK for a named source and salt. One place decides which KDF a source uses. */
    fun kekFor(source: String, secret: String, saltB64: String): SecretKey = when (source) {
        SOURCE_ACCOUNT -> kekForAccount(secret, saltB64)
        SOURCE_PHRASE -> kekForPhrase(secret, saltB64)
        SOURCE_ANSWER -> kekForAnswer(secret, saltB64)
        else -> throw IllegalArgumentException("unknown recovery source")
    }

    /** The KEK a stored wrap asks for: its own source and its own salt, so the two can never drift apart. */
    fun kekFor(wrap: RecoveryWrap, secret: String): SecretKey = kekFor(wrap.source, secret, wrap.salt)

    private fun derive(secret: String, saltB64: String, iterations: Int): SecretKey {
        val spec = PBEKeySpec(secret.toCharArray(), VaultCrypto.fromB64(saltB64), iterations, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return SecretKeySpec(raw, "AES")
    }

    /** The vault key, sealed under [kek]. A fresh salt per wrap; the same salt must be used to unwrap. */
    fun wrap(
        vaultKey: SecretKey,
        kek: SecretKey,
        source: String,
        saltB64: String = newSaltB64(),
        nowMs: Long = System.currentTimeMillis()
    ): RecoveryWrap {
        // SOURCE_ANSWER was added on 24 Dec (Ahmed's security question) with its own KEK, but the two whitelists
        // that guard a wrap were left at two kinds, so every answer-sealed wrap threw here and no answer wrap could
        // be read back. The write path and the read path have to know the same set of sources.
        require(source == SOURCE_ACCOUNT || source == SOURCE_PHRASE || source == SOURCE_ANSWER) { "unknown recovery source" }
        val iv = newIv()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, kek, GCMParameterSpec(TAG_BITS, iv))
        val ct = cipher.doFinal(vaultKey.encoded)
        return RecoveryWrap(
            v = VERSION,
            source = source,
            salt = saltB64,
            iv = VaultCrypto.toB64(iv),
            ct = VaultCrypto.toB64(ct),
            at = nowMs
        )
    }

    /**
     * The vault key, or null when this KEK is not the one that sealed it (wrong account, wrong phrase, or a
     * wrap edited on disk). The GCM tag is the answer: there is no "maybe" and no half-open vault.
     */
    fun unwrap(wrap: RecoveryWrap, kek: SecretKey): SecretKey? = try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, kek, GCMParameterSpec(TAG_BITS, VaultCrypto.fromB64(wrap.iv)))
        SecretKeySpec(cipher.doFinal(VaultCrypto.fromB64(wrap.ct)), "AES")
    } catch (e: Exception) {
        null
    }
}

/**
 * What is stored for a recovery. Small on purpose: no PIN, no uid, nothing that identifies the person beyond
 * the salt and the sealed key. `source` says which KEK opens it.
 */
data class RecoveryWrap(
    val v: Int = VaultRecoveryKey.VERSION,
    val source: String,
    val salt: String,
    val iv: String,
    val ct: String,
    val at: Long
) {
    fun toMap(): Map<String, Any?> = linkedMapOf(
        "v" to v,
        "source" to source,
        "salt" to salt,
        "iv" to iv,
        "ct" to ct,
        "at" to at
    )

    companion object {
        private val B64 = Regex("^[A-Za-z0-9+/]+={0,2}$")

        /** Null for anything that is not a complete, well-shaped wrap: a broken one must never be trusted. */
        fun from(value: Any?): RecoveryWrap? {
            val map = Json.asObject(value) ?: return null
            val v = Json.number(map["v"])?.toInt() ?: return null
            if (v != VaultRecoveryKey.VERSION) return null
            val source = Json.string(map["source"]) ?: return null
            if (source != VaultRecoveryKey.SOURCE_ACCOUNT && source != VaultRecoveryKey.SOURCE_PHRASE &&
                source != VaultRecoveryKey.SOURCE_ANSWER
            ) return null
            val salt = Json.string(map["salt"]) ?: return null
            val iv = Json.string(map["iv"]) ?: return null
            val ct = Json.string(map["ct"]) ?: return null
            if (!B64.matches(salt) || salt.length != 24) return null
            if (!B64.matches(iv) || iv.length != 16) return null
            if (!B64.matches(ct) || ct.length < 24) return null
            val at = Json.number(map["at"])?.toLong() ?: 0L
            return RecoveryWrap(v, source, salt, iv, ct, at)
        }

        fun parse(text: String?): RecoveryWrap? = if (text.isNullOrBlank()) null else from(Json.parse(text))
    }
}
