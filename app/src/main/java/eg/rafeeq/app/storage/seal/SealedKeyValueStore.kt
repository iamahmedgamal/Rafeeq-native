package eg.rafeeq.app.storage.seal

import eg.rafeeq.app.storage.KeyValueStore

/**
 * A [KeyValueStore] that keeps its values sealed on disk and hands them back as the plain text every
 * caller already expects.
 *
 * This is the seam the whole change rests on: the app's lanes read and write through one [KeyValueStore]
 * (see `SyncingKeyValueStore`), so sealing here encrypts expenses, goals, the assistant's conversations,
 * the worship log, saved trips, settings and the vault's lock without a single lane learning about it.
 *
 * Three behaviours worth stating:
 *  - A value written before the seal existed is returned untouched ([LocalSeal.Opened.Value] with
 *    `sealed = false`). Nothing disappears on upgrade; [SealMigration] re-seals the backlog once.
 *  - A value that does not open is answered with null, counted in [unreadable] and reported through
 *    [SealHealth], never with a guessed value: a caller that got garbage would parse it as a corrupt
 *    document, and one that got "" would overwrite a document it never read.
 *  - With no [LocalSeal] (a device whose Keystore cannot make the key) every read of a plain value passes
 *    through, so the app keeps working exactly as it did before this existed; a value that *is* sealed is
 *    answered as unreadable rather than handed back as its own ciphertext.
 *
 * Writing over a value that cannot be opened is the silent loss this class now refuses. If the key is gone
 * and the person edits their expenses, the old ciphertext is kept under [LOST_PREFIX] + key before the new
 * value replaces it, so a device that recovers its key can still read what was there. The write itself goes
 * through: refusing it would mean the person's new entry silently does not save.
 *
 * Sync is unaffected: [get] returns plain text, so `SyncPayloads` hashes and uploads the same bytes as
 * before, and an applied download is written through [set], which seals it on the way to disk.
 */
class SealedKeyValueStore(
    private val inner: KeyValueStore,
    private val sealOf: () -> LocalSeal?,
) : KeyValueStore {

    /** How many stored values could not be opened. Also mirrored into [SealHealth] for the account line. */
    @Volatile var unreadable: Int = 0
        private set

    /** Keys this instance has already seen fail to open: the ones whose next write must not drop the bytes. */
    private val seenUnreadable = java.util.Collections.synchronizedSet(HashSet<String>())

    constructor(inner: KeyValueStore, seal: LocalSeal?) : this(inner, { seal })

    override fun get(key: String): String? {
        val raw = inner.get(key) ?: return null
        val seal = sealOf()
        if (seal == null) {
            // No usable Keystore. A plain value is still readable; a sealed one is not, and handing its
            // ciphertext to a parser would only produce a "corrupt document" - say nothing instead.
            if (raw.startsWith(LocalSeal.TEXT_PREFIX)) {
                fail(key)
                return null
            }
            return raw
        }
        return when (val opened = seal.openText(raw)) {
            is LocalSeal.Opened.Value -> opened.text
            LocalSeal.Opened.Missing -> null
            is LocalSeal.Opened.Unreadable -> {
                fail(key)
                null
            }
            else -> null
        }
    }

    override fun set(key: String, value: String) {
        val seal = sealOf()
        if (seal == null) {
            // Locked out (sealed data on disk, no key). Nothing to encrypt with, so the new value is written
            // as it is - but the bytes it would have covered are kept first, and the app says so.
            keepSealedWithoutKey(key)
            inner.set(key, value)
            return
        }
        keepWhatCannotBeOpened(key, seal)
        inner.set(key, seal.sealText(value))
    }

    override fun remove(key: String) = inner.remove(key)

    override fun writeDurably(changes: Map<String, String?>): Boolean {
        val seal = sealOf()
        val encoded = LinkedHashMap<String, String?>()
        for ((key, value) in changes) {
            if (value == null) {
                encoded[key] = null
            } else {
                if (seal == null) keepSealedWithoutKey(key) else keepWhatCannotBeOpened(key, seal)
                encoded[key] = seal?.sealText(value) ?: value
            }
        }
        return inner.writeDurably(encoded)
    }

    override fun keys(): Set<String> = inner.keys()

    /**
     * Seals every plain value this store already holds, and answers how many it rewrote. Idempotent: a
     * value already sealed is left exactly as it is, so a second run costs one string comparison per key.
     * A value that does not open is left alone rather than overwritten with something that opens.
     */
    fun resealPlain(): Int {
        val seal = sealOf() ?: return 0
        var rewritten = 0
        for (key in inner.keys()) {
            val raw = inner.get(key) ?: continue
            if (seal.isSealedText(raw)) continue
            if (raw.isBlank()) continue
            inner.set(key, seal.sealText(raw))
            rewritten++
        }
        return rewritten
    }

    /**
     * Before a write replaces [key], keep the bytes of a value that cannot be opened. The copy is raw
     * ciphertext under [LOST_PREFIX] + key, written once: a second overwrite must not replace the oldest
     * (and therefore the most complete) copy with a later one.
     *
     * Cost: one decrypt attempt per write, on every device. A write happens only when the person saves
     * something, and the alternative was a value tampered with in place slipping past on a device whose
     * SealHealth had not flagged anything yet — the promise is that nothing is written over.
     */
    private fun keepWhatCannotBeOpened(key: String, seal: LocalSeal) {
        val raw = inner.get(key) ?: return
        if (!seal.isSealedText(raw)) return
        // Always try to open it, even on a device that looks healthy: a value tampered with in place is unreadable
        // without SealHealth having flagged anything yet, and the promise is that nothing is written over. The cost
        // is one decrypt per write, and a write happens only when the person saves something.
        if (seal.openText(raw) !is LocalSeal.Opened.Unreadable) return
        val lostKey = LOST_PREFIX + key
        if (inner.get(lostKey) == null) inner.set(lostKey, raw)
        fail(key)
    }

    /** The no-key case: a sealed value about to be covered is copied aside first, never dropped. */
    private fun keepSealedWithoutKey(key: String) {
        val raw = inner.get(key) ?: return
        if (!raw.startsWith(LocalSeal.TEXT_PREFIX)) return
        val lostKey = LOST_PREFIX + key
        if (inner.get(lostKey) == null) inner.set(lostKey, raw)
        fail(key)
    }

    private fun fail(key: String) {
        unreadable++
        seenUnreadable.add(key)
        SealHealth.note(key)
    }

    companion object {
        /**
         * Where a value that could not be opened is kept when something writes over it. Not a synced key
         * (`SyncPayloads` maps only the keys it knows), so it stays on this device.
         */
        const val LOST_PREFIX = "rfq_lost:"
    }
}
