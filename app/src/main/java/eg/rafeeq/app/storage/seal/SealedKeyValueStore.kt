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
 *  - A value that does not open is answered with null and counted in [unreadable], never with a guessed
 *    value: a caller that got garbage would parse it as a corrupt document, and one that got "" would
 *    overwrite a document it never read.
 *  - With no [LocalSeal] (a device whose Keystore cannot make the key) every call passes through, so the
 *    app keeps working exactly as it did before this existed.
 *
 * Sync is unaffected: [get] returns plain text, so `SyncPayloads` hashes and uploads the same bytes as
 * before, and an applied download is written through [set], which seals it on the way to disk.
 */
class SealedKeyValueStore(
    private val inner: KeyValueStore,
    private val sealOf: () -> LocalSeal?,
) : KeyValueStore {

    /** How many stored values could not be opened. Read by the seal's own diagnostics, never by a screen. */
    @Volatile var unreadable: Int = 0
        private set

    constructor(inner: KeyValueStore, seal: LocalSeal?) : this(inner, { seal })

    override fun get(key: String): String? {
        val raw = inner.get(key) ?: return null
        val seal = sealOf()
        if (seal == null) {
            // No usable Keystore. A plain value is still readable; a sealed one is not, and handing its
            // ciphertext to a parser would only produce a "corrupt document" - say nothing instead.
            if (raw.startsWith(LocalSeal.TEXT_PREFIX)) {
                unreadable++
                return null
            }
            return raw
        }
        return when (val opened = seal.openText(raw)) {
            is LocalSeal.Opened.Value -> opened.text
            LocalSeal.Opened.Missing -> null
            is LocalSeal.Opened.Unreadable -> {
                unreadable++
                null
            }
            else -> null
        }
    }

    override fun set(key: String, value: String) {
        val seal = sealOf()
        inner.set(key, seal?.sealText(value) ?: value)
    }

    override fun remove(key: String) = inner.remove(key)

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
}
