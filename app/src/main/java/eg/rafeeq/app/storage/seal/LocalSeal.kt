package eg.rafeeq.app.storage.seal

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * The device-local seal: AES-256-GCM over the app's own data, with a key that never leaves this phone.
 *
 * Why it exists: only the vault was encrypted. Everything else the app keeps on the device — expenses,
 * goals, the assistant's saved conversations, the worship log, saved trips, product reports, the vault's
 * document index — sat in SharedPreferences and filesDir as readable text, so anyone who can read the
 * app's private directory (root, a forensic image, a backup made with a rooted tool) reads the person's
 * life without ever knowing the vault PIN. [SealedKeyValueStore], [eg.rafeeq.app.storage.PrefsStore] and
 * [eg.rafeeq.app.vault.FileVaultDocuments] put this in front of those stores.
 *
 * Shape of a sealed value, text form (SharedPreferences values are strings):
 *
 *     rfq1:<base64 iv>:<base64 ciphertext+tag>
 *
 * and byte form (files): the 5 bytes `RFQS1`, the 12-byte IV, then ciphertext+tag.
 *
 * The tag is the point: a value that was edited on disk fails to open instead of opening as something
 * else. [openText]/[openBytes] therefore keep three outcomes apart — sealed-and-opened, plain (written
 * before this existed, or written by a build without a usable Keystore), and unreadable — because a
 * caller that cannot tell them apart writes an empty screen over somebody's data (see
 * [eg.rafeeq.app.storage.Stored] for the same reasoning on the read path).
 *
 * Cost: one AES-GCM pass per value, tens of microseconds. The Keystore is touched once per process to
 * unwrap this data key (see [LocalSealProvider]); per-value Keystore calls would cost milliseconds each
 * and would be felt on the launch path, which is the speed this must not break.
 *
 * No Android types here on purpose: everything in this file runs on a plain JVM, so the format, the
 * migration and the failure paths are covered by ordinary unit tests (LocalSealTest, SealedKeyValueStoreTest,
 * SealMigrationTest).
 */
class LocalSeal(
    private val dataKey: SecretKey,
    private val random: SecureRandom = SecureRandom(),
) {

    /**
     * What was found on disk. Three outcomes, kept apart on purpose: `sealed` says whether the value was
     * ciphertext (so a migration knows it still has work to do), and [Unreadable] is never answered as
     * empty data.
     */
    sealed interface Opened {
        /** Text that opened, or plain text written before the seal existed. */
        data class Value(val text: String, val sealed: Boolean) : Opened
        /** Bytes that opened, or plain bytes written before the seal existed. */
        class Bytes(val bytes: ByteArray, val sealed: Boolean) : Opened
        /** Nothing stored. */
        object Missing : Opened
        /** Stored, sealed, and it does not open: a different key, or the bytes were changed. */
        data class Unreadable(val detail: String) : Opened
    }

    fun sealText(plain: String): String {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val box = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plain.toByteArray(Charsets.UTF_8))
        return TEXT_PREFIX + b64(iv) + ":" + b64(box)
    }

    /** Opens [raw] as this seal wrote it, or hands back plain text untouched (a pre-seal value). */
    fun openText(raw: String?): Opened {
        if (raw == null) return Opened.Missing
        if (!raw.startsWith(TEXT_PREFIX)) {
            // Plain, i.e. written before the seal existed. Blank stays Missing: the stores already
            // answer "nothing" for a blank value, and they must keep doing so.
            return if (raw.isBlank()) Opened.Missing else Opened.Value(raw, sealed = false)
        }
        val body = raw.substring(TEXT_PREFIX.length)
        val split = body.indexOf(':')
        if (split <= 0) return Opened.Unreadable("no iv separator")
        return try {
            val iv = unb64(body.substring(0, split))
            val box = unb64(body.substring(split + 1))
            if (iv.size != IV_BYTES || box.isEmpty()) return Opened.Unreadable("bad iv or empty box")
            Opened.Value(String(cipher(Cipher.DECRYPT_MODE, iv).doFinal(box), Charsets.UTF_8), sealed = true)
        } catch (e: Exception) {
            Opened.Unreadable(e.javaClass.simpleName)
        }
    }

    fun sealBytes(plain: ByteArray): ByteArray {
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val box = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(plain)
        return MAGIC + iv + box
    }

    /** Opens a file's bytes: sealed by [sealBytes], or plain (a file written before the seal existed). */
    fun openBytes(raw: ByteArray?): Opened {
        if (raw == null || raw.isEmpty()) return Opened.Missing
        if (!looksSealed(raw)) return Opened.Bytes(raw, sealed = false)
        // A file that starts with the magic and then stops (a write cut off by a kill or a full disk) is a
        // TRUNCATED sealed file, not a plain one: handing it back as plain data let a caller parse garbage as a
        // legacy file and save over it.
        if (raw.size < MAGIC.size + IV_BYTES + 1) return Opened.Unreadable("truncated")
        return try {
            val iv = raw.copyOfRange(MAGIC.size, MAGIC.size + IV_BYTES)
            val box = raw.copyOfRange(MAGIC.size + IV_BYTES, raw.size)
            if (box.isEmpty()) return Opened.Unreadable("empty box")
            Opened.Bytes(cipher(Cipher.DECRYPT_MODE, iv).doFinal(box), sealed = true)
        } catch (e: Exception) {
            Opened.Unreadable(e.javaClass.simpleName)
        }
    }

    fun isSealedText(raw: String?): Boolean = raw != null && raw.startsWith(TEXT_PREFIX)

    fun isSealedBytes(raw: ByteArray?): Boolean = looksSealed(raw)

    /**
     * One Cipher per thread, re-initialised per value. `Cipher.getInstance` is a provider lookup that costs
     * tens of microseconds on Android - more than the AES-GCM pass it is there to do - and the launch path
     * reads a few dozen values, so the instance is kept and only `init` runs per call. Cipher is not
     * thread-safe, which is exactly what a ThreadLocal is for.
     */
    private val ciphers = ThreadLocal.withInitial { Cipher.getInstance("AES/GCM/NoPadding") }

    private fun cipher(mode: Int, iv: ByteArray): Cipher =
        ciphers.get().apply { init(mode, dataKey, GCMParameterSpec(TAG_BITS, iv)) }

    companion object {
        /** Bumped only if the envelope changes shape; a value under an older prefix is left readable as plain. */
        const val TEXT_PREFIX = "rfq1:"

        /** `RFQS1` — a file written by [sealBytes] starts with these five bytes. */
        val MAGIC = byteArrayOf(0x52, 0x46, 0x51, 0x53, 0x31)

        const val IV_BYTES = 12
        const val TAG_BITS = 128
        const val KEY_BYTES = 32
        const val ALGORITHM = "AES"

        fun randomKey(random: SecureRandom = SecureRandom()): SecretKey =
            SecretKeySpec(ByteArray(KEY_BYTES).also { random.nextBytes(it) }, ALGORITHM)

        fun keyOf(raw: ByteArray): SecretKey = SecretKeySpec(raw, ALGORITHM)

        /**
         * Whether these bytes carry the seal's magic. Static on purpose: the check for "is there sealed
         * data on this device" has to run when no key exists to build a [LocalSeal] with. The magic alone is the
         * test, not the length: a truncated sealed file is still sealed data, and answering "no sealed data" for it
         * would let the provider mint a fresh key over a file it could not read.
         */
        fun looksSealed(raw: ByteArray?): Boolean {
            if (raw == null || raw.size < MAGIC.size) return false
            for (i in MAGIC.indices) if (raw[i] != MAGIC[i]) return false
            return true
        }

        private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

        private val REVERSE = IntArray(128) { -1 }.also { table ->
            ALPHABET.forEachIndexed { index, c -> table[c.code] = index }
        }

        /**
         * Standard Base64 with padding, written out here on purpose. `java.util.Base64` is API 26 and this app's floor
         * is Android 7 (minSdk 24), where touching it is a NoClassDefFoundError - an Error, so the `catch (Exception)`
         * around [LocalSealProvider.resolve] would not catch it either, and the seal sits on the launch path.
         * `android.util.Base64` would work there but would put an Android type in this file, whose whole point is that
         * the format and its failure paths run on a plain JVM. The output is byte-for-byte what `java.util.Base64`
         * writes, so every value already sealed on disk still decodes.
         */
        fun b64(bytes: ByteArray): String {
            val out = StringBuilder((bytes.size + 2) / 3 * 4)
            var i = 0
            while (i + 3 <= bytes.size) {
                val n = ((bytes[i].toInt() and 0xFF) shl 16) or
                    ((bytes[i + 1].toInt() and 0xFF) shl 8) or (bytes[i + 2].toInt() and 0xFF)
                out.append(ALPHABET[(n ushr 18) and 63]).append(ALPHABET[(n ushr 12) and 63])
                    .append(ALPHABET[(n ushr 6) and 63]).append(ALPHABET[n and 63])
                i += 3
            }
            when (bytes.size - i) {
                1 -> {
                    val n = (bytes[i].toInt() and 0xFF) shl 16
                    out.append(ALPHABET[(n ushr 18) and 63]).append(ALPHABET[(n ushr 12) and 63]).append("==")
                }
                2 -> {
                    val n = ((bytes[i].toInt() and 0xFF) shl 16) or ((bytes[i + 1].toInt() and 0xFF) shl 8)
                    out.append(ALPHABET[(n ushr 18) and 63]).append(ALPHABET[(n ushr 12) and 63])
                        .append(ALPHABET[(n ushr 6) and 63]).append("=")
                }
            }
            return out.toString()
        }

        fun unb64(text: String): ByteArray {
            val clean = text.trim()
            if (clean.length % 4 != 0) throw IllegalArgumentException("base64 length ${clean.length}")
            val out = java.io.ByteArrayOutputStream(clean.length / 4 * 3)
            var i = 0
            while (i < clean.length) {
                val pad2 = clean[i + 2] == '='
                val pad3 = clean[i + 3] == '='
                val n = (value(clean[i]) shl 18) or (value(clean[i + 1]) shl 12) or
                    ((if (pad2) 0 else value(clean[i + 2])) shl 6) or (if (pad3) 0 else value(clean[i + 3]))
                out.write((n ushr 16) and 0xFF)
                if (!pad2) out.write((n ushr 8) and 0xFF)
                if (!pad3) out.write(n and 0xFF)
                i += 4
            }
            return out.toByteArray()
        }

        private fun value(c: Char): Int {
            val v = if (c.code < 128) REVERSE[c.code] else -1
            if (v < 0) throw IllegalArgumentException("base64 character")
            return v
        }
    }
}
