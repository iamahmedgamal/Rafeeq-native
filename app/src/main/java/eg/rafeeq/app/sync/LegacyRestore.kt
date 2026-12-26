package eg.rafeeq.app.sync

import eg.rafeeq.app.migration.LegacyImport
import eg.rafeeq.app.storage.KeyValueStore

/**
 * The one-shot bridge from the old WebView app into the native stores.
 *
 * What [LegacyImport] is (read at branch muse/native-phase1 @ a8aba7f4):
 * a pure parser. It takes the dump string `{"ls": {key: jsonString, ...},
 * "vault": {"meta": ..., "docs": [...], "expectedVaultDocs": n}}` and returns the
 * known keys whose values parse as JSON, plus a count of vault documents. It does
 * NOT read any store, does NOT write anything, and does NOT return the vault
 * documents themselves — only their count.
 *
 * What this runner adds: it writes the parsed keys into the [KeyValueStore] exactly
 * once, and only where the native store does not already hold that key (native data
 * wins over an old dump). It runs at first launch through [SyncBootstrap].
 *
 * What is still unknown, and therefore deliberately NOT done here:
 * - Who produces the dump string. No caller of [LegacyImport] was found among the
 *   files read on this branch, and there is no WebView / JS bridge in the native
 *   tree that could read the old app's localStorage. The seam is [LegacyDumpSource]:
 *   it returns null today ([NoLegacyDumpSource]), so the runner no-ops, and the
 *   moment a producer exists (old-app export, a file the user picks, a debug
 *   paste box) it plugs in here without touching the runner.
 * - The vault documents inside the dump. [LegacyImport] counts them and checks
 *   the count against `expectedVaultDocs`, but never hands them out, so this
 *   runner cannot apply them. They are reported in [LegacyRestoreResult] as
 *   `vaultDocsInDump` + a `vault_docs_not_applied` problem; applying them needs
 *   the dump's `vault.docs` re-read plus the user's PIN (they may be sealed),
 *   which is a small follow-up in the import UI, not a silent background step.
 * - Whether the old app's export still exists on a device that already moved to
 *   native: if the user already reinstalled the old app, its localStorage is gone
 *   and there is nothing to import — the cloud restore is the path then.
 */
object LegacyRestore {

    /** Set once a dump has been processed, so the import never runs twice. */
    const val DONE_KEY = "rfq_legacy_import_done_v1"

    /** Produces the old-app dump, or null when there is none to import. */
    interface LegacyDumpSource {
        fun readDump(): String?
    }

    /** No producer exists in this tree yet: importing is a no-op until one plugs in. */
    object NoLegacyDumpSource : LegacyDumpSource {
        override fun readDump(): String? = null
    }

    data class LegacyRestoreResult(
        val didRun: Boolean,
        val appliedKeys: List<String> = emptyList(),
        val skippedPresentKeys: List<String> = emptyList(),
        val vaultDocsInDump: Int = 0,
        val problems: List<String> = emptyList()
    )

    /** Runs once, when a dump is available and the marker is absent. Never throws. */
    fun restoreIfNeeded(dumpSource: LegacyDumpSource, store: KeyValueStore): LegacyRestoreResult {
        if (store.get(DONE_KEY) != null) {
            return LegacyRestoreResult(didRun = false, problems = listOf("already_done"))
        }
        val dump = try {
            dumpSource.readDump()
        } catch (e: Exception) {
            null
        } ?: return LegacyRestoreResult(didRun = false)
        return restoreFromDump(dump, store)
    }

    /** Parses [dump] and applies its known keys. Never throws. */
    fun restoreFromDump(dump: String, store: KeyValueStore): LegacyRestoreResult {
        if (dump.isBlank()) return LegacyRestoreResult(didRun = false, problems = listOf("empty_dump"))
        val result = try {
            LegacyImport.parse(dump)
        } catch (e: Exception) {
            return LegacyRestoreResult(didRun = false, problems = listOf("parse_failed"))
        }
        val problems = result.problems.toMutableList()
        if ("bad_dump" in problems) {
            // Unparseable input: do not mark done, so a corrected dump can retry.
            return LegacyRestoreResult(didRun = false, problems = problems)
        }
        val applied = ArrayList<String>()
        val skipped = ArrayList<String>()
        for ((key, value) in result.keys) {
            if (store.get(key) != null) {
                skipped.add(key)
            } else {
                store.set(key, value)
                applied.add(key)
            }
        }
        if (result.vaultDocs > 0) {
            // Counted by LegacyImport, not returned by it: see the class note.
            problems.add("vault_docs_not_applied:${result.vaultDocs}")
        }
        // Done only when nothing was left behind (build review, 25 Dec): the marker used to be written even with
        // vault documents still unapplied, so the one pass that could have retried them was closed for good and the
        // person never learned what did not arrive. With problems the marker stays off and the next launch tries
        // again - [restoreIfNeeded] is the only reader, and a dump that is still there is still worth applying.
        if (problems.isEmpty()) store.set(DONE_KEY, "1")
        return LegacyRestoreResult(
            didRun = true,
            appliedKeys = applied,
            skippedPresentKeys = skipped,
            vaultDocsInDump = result.vaultDocs,
            problems = problems
        )
    }
}
