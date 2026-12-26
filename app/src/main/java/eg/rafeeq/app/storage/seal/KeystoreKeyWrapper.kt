package eg.rafeeq.app.storage.seal

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The Android Keystore half of the local seal: a hardware-backed AES-256 key that wraps the data key
 * ([LocalSeal]'s key) and can only be unwrapped on this device.
 *
 * Two levels, on purpose. Calling the Keystore once per stored value would cost milliseconds per read and
 * the app reads a few dozen values on the launch path, which is exactly the read speed this must not
 * break. So the Keystore key wraps one random 32-byte data key (a "DEK"), the wrapped DEK sits in a
 * plain preferences file, and every value is sealed with the DEK in memory — one Keystore call per
 * process, then microseconds per value.
 *
 * Nothing here asks for user authentication: the widgets, the prayer alarms and the boot receiver must
 * read this data with the screen locked and nobody present, and a key that needs a fingerprint would
 * make a scheduled adhan impossible.
 */
class KeystoreKeyWrapper(private val alias: String = DEFAULT_ALIAS) : KeyWrapper {

    override fun wrap(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val box = cipher.doFinal(plain)
        // The Keystore picks the IV (randomised encryption is required for GCM); it has to travel with the box.
        return cipher.iv + box
    }

    override fun unwrap(wrapped: ByteArray): ByteArray {
        if (wrapped.size <= IV_BYTES) throw IllegalArgumentException("wrapped key too short")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, wrapped, 0, IV_BYTES))
        return cipher.doFinal(wrapped, IV_BYTES, wrapped.size - IV_BYTES)
    }

    /** The Keystore entry, generated on first use. */
    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val DEFAULT_ALIAS = "rafeeq_local_seal_v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}

/**
 * Resolves this process's [LocalSeal]: read the wrapped data key, unwrap it with the Keystore once, keep
 * it in memory for the rest of the process.
 *
 * [of] answers null when the seal cannot be built on this device (a Keystore that refuses GCM, an OEM
 * build with a broken provider). Null means "store plain, as before": an app that cannot encrypt must
 * still open, and losing a person's expenses because their phone's Keystore misbehaves would be a worse
 * failure than the one this feature fixes. [status] records which of the two happened so a screen or a
 * report can say it instead of guessing.
 */
object LocalSealProvider {

    /** Wrapped data key: this file is not sealed itself (it holds the wrapped key, not data). */
    const val KEY_PREFS = "rafeeq_local_keys"
    const val DEK_KEY = "dek1"

    const val STATUS_READY = "ready"
    const val STATUS_NEW = "new"
    const val STATUS_UNAVAILABLE = "unavailable"

    /**
     * Sealed data is on this device but the key that opens it is not: the device is locked out, not new.
     * No key is created, sealed values read as unreadable, and nothing writes over them.
     */
    const val STATUS_LOCKED_OUT = "locked-out"

    // One field, not two (main, 25 Dec): `resolved` and `seal` were separate volatiles, so a reader on another
    // thread could see the "done" flag set while the seal was still null and be told this device has no keystore.
    // `status` and `detail` stay on their own - several paths below rewrite them independently of the seal.
    @Volatile private var resolvedSeal: Pair<Boolean, LocalSeal?>? = null
    @Volatile private var status: String = "unknown"
    @Volatile private var detail: String = ""

    fun of(context: Context): LocalSeal? {
        resolvedSeal?.let { (_, sealed) -> return sealed }
        synchronized(this) {
            resolvedSeal?.let { (_, sealed) -> return sealed }
            val built = try {
                resolve(context.applicationContext)
            } catch (e: Exception) {
                detail = e.javaClass.simpleName
                status = STATUS_UNAVAILABLE
                null
            }
            resolvedSeal = true to built
            return built
        }
    }

    fun status(): String = status
    fun detail(): String = detail

    /**
     * What to do when the app asks for the seal. Pulled out of [resolve] as a pure function so the lock-out
     * recovery is testable without a Keystore: a device with a wrapped key is ready; a device without one
     * that still holds live sealed data is locked out and gets no new key; a device whose only sealed values
     * are the `rfq_lost:` copies of things it could not open is treated as new, so the seal starts again
     * once the unreadable values have been replaced (see [SealPresence.anySealedValue]).
     */
    fun decision(hasWrappedKey: Boolean, hasLiveSealedData: Boolean): String = when {
        hasWrappedKey -> STATUS_READY
        hasLiveSealedData -> STATUS_LOCKED_OUT
        else -> STATUS_NEW
    }

    private fun resolve(context: Context): LocalSeal? {
        val wrapper = KeystoreKeyWrapper()
        val prefs = context.getSharedPreferences(KEY_PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(DEK_KEY, null)
        if (!stored.isNullOrBlank()) {
            // The wrapped key is here but the Keystore will not open it: a restore to a new device, a reset Keystore,
            // or an OEM provider that refuses. That is a LOCKED-OUT device, not one that cannot seal - it must never
            // mint a fresh key over live sealed data, and it must never be reported as "store plain".
            var raw: ByteArray? = null
            var last: Exception? = null
            for (attempt in 1..2) {
                try {
                    raw = wrapper.unwrap(LocalSeal.unb64(stored))
                    last = null
                    break
                } catch (e: Exception) {
                    last = e
                }
            }
            val key = raw
            if (key == null) {
                status = STATUS_LOCKED_OUT
                detail = "dek: " + (last?.javaClass?.simpleName ?: "unknown")
                return null
            }
            if (key.size != LocalSeal.KEY_BYTES) throw IllegalStateException("data key is ${key.size} bytes")
            status = STATUS_READY
            return LocalSeal(LocalSeal.keyOf(key))
        }
        // No wrapped key. Before treating this as a first run, check whether the device already holds sealed
        // data: if it does, the key is gone (a lost Keystore, preferences restored without it) and making a
        // fresh one would show an empty app and let the first save write over data that was only unreadable.
        // That is a locked-out device, and it says so instead.
        if (decision(hasWrappedKey = false, hasLiveSealedData = SealPresence.hasSealedData(context)) == STATUS_LOCKED_OUT) {
            status = STATUS_LOCKED_OUT
            detail = "sealed data on disk, no wrapped key"
            return null
        }
        // First run of a build with the seal: make the data key and store it wrapped. Plain values already
        // on disk stay readable (LocalSeal.openText hands them back untouched) until SealMigration re-seals them.
        val fresh = LocalSeal.randomKey()
        // A key that did not reach the disk is a key that exists only in this process: everything it seals becomes
        // unreadable on the next launch, and the launch after that sees sealed data with no wrapped key (locked out).
        val saved = prefs.edit().putString(DEK_KEY, LocalSeal.b64(wrapper.wrap(fresh.encoded))).commit()
        if (!saved) throw IllegalStateException("data key not persisted")
        status = STATUS_NEW
        return LocalSeal(fresh)
    }
}

/** Wraps and unwraps the data key. A seam so the seal's format and its stores are testable without Android. */
interface KeyWrapper {
    fun wrap(plain: ByteArray): ByteArray
    fun unwrap(wrapped: ByteArray): ByteArray
}
