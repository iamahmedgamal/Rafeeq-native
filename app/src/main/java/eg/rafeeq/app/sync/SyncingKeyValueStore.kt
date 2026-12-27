package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore

/**
 * The local-write hook that makes "upload after a local write" true without touching
 * any lane: every store write in the app already goes through the [KeyValueStore] the
 * activity hands to [eg.rafeeq.app.core.AppServices], so wrapping that store observes
 * all of them. A write to a synced key marks its document dirty through [onDirty];
 * anything else passes through silently.
 *
 * The one write that must NOT mark dirty is a download being applied: [runSilenced]
 * wraps exactly those writes, so an applied remote never echoes back up.
 * [SyncMeta] bookkeeping keys are not synced keys, so they never mark dirty either.
 *
 * Known gap, documented in SYNC.md: vault documents live in a file
 * ([eg.rafeeq.app.vault.FileVaultDocuments]), not in this store. Their changes are
 * picked up on the next launch/sign-in sync and when the vault meta changes; the
 * vault screen calling `SyncBootstrap.noteVaultChanged()` after a save is the
 * follow-up that closes the gap.
 */
class SyncingKeyValueStore(private val inner: KeyValueStore) : KeyValueStore {

    /** Set by [SyncBootstrap] once the engine exists; no-op until then. */
    /** (docId, key, deleted) — key-level stamps feed SyncMerge. */
    @Volatile var onDirty: (String, String, Boolean) -> Unit = { _, _, _ -> }

    private val silenced = ThreadLocal<Boolean>()

    override fun get(key: String): String? = inner.get(key)

    override fun set(key: String, value: String) {
        inner.set(key, value)
        if (silenced.get() != true) SyncPayloads.docIdForKey(key)?.let { onDirty(it, key, false) }
    }

    override fun remove(key: String) {
        inner.remove(key)
        if (silenced.get() != true) SyncPayloads.docIdForKey(key)?.let { onDirty(it, key, true) }
    }

    override fun keys(): Set<String> = inner.keys()

    override fun writeDurably(changes: Map<String, String?>): Boolean {
        if (!inner.writeDurably(changes)) return false
        if (silenced.get() != true) for ((key, value) in changes) {
            SyncPayloads.docIdForKey(key)?.let { onDirty(it, key, value == null) }
        }
        return true
    }

    /** Runs [block] with dirty-marking off, restoring the previous state afterwards. */
    fun <T> runSilenced(block: () -> T): T {
        val was = silenced.get()
        silenced.set(true)
        try {
            return block()
        } finally {
            if (was == null) silenced.remove() else silenced.set(was)
        }
    }
}
