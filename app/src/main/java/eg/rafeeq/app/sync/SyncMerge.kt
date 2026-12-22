package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json

/**
 * Item-level merge for key/value sync groups (Instinct review 2026-12-10:
 * document-level last-write-wins silently overwrites cross-device edits).
 *
 * Payload stays envelope schema v1 and keeps the `{"keys": {...}}` shape, so an
 * older build still reads it (it ignores the extra fields). Two optional
 * sidecars ride along:
 * - `keyTimes`: per-key last-change millis on the writing device.
 * - `deletedKeys`: per-key deletion tombstones (millis), so a deleted key is
 *   not resurrected by the other device's older copy.
 *
 * Merge rule, per key: the side with the newer key time wins; a tombstone
 * newer than the other side's key time deletes. When both sides changed the
 * same key since the last agreed sync and the values differ, that is a real
 * conflict: the newer still wins (someone must), but the conflict is
 * REPORTED in [MergeResult.conflicts] instead of happening silently, and the
 * engine records it for the status UI.
 *
 * Inside a key whose value is a JSON array of objects carrying `id` (expenses
 * rows, family members, goals), items merge by id with the item's own
 * `updatedAt`/`createdAt` as its time, so two devices adding different rows
 * both survive. Expense row deletions ARE tombstoned: the synced sidecar
 * `rfq_expenses_deleted_v1` holds {"id","deletedAt"} rows, merges by id like
 * any row array, and after the per-key merge every tombstoned id is stripped
 * from the merged expenses array, so a deleted row cannot return from the
 * other device (ids are unique; re-adding mints a new one). Goals carry
 * the same sidecar (`rfq_goals_deleted_v1`) and the same stripping.
 *
 * Vault/homeOrder/settings do not merge here: vault rows are ciphertext with
 * their own meta coupling, home order is one list, settings are three scalars
 * where per-key merge below already applies via the key/value path.
 */
object SyncMerge {

    data class Conflict(val docId: String, val key: String, val keptRemote: Boolean, val at: Long)

    data class MergeResult(
        /** Merged payload string, ready to apply locally and/or upload. */
        val payload: String,
        val conflicts: List<Conflict>,
        /** True when merged differs from the local payload (apply it). */
        val changedLocal: Boolean,
        /** True when merged differs from the remote payload (upload it). */
        val changedRemote: Boolean
    )

    private class Side(
        val keys: Map<String, String>,
        val keyTimes: Map<String, Long>,
        val deletedKeys: Map<String, Long>,
        val docTime: Long
    ) {
        fun timeOf(key: String): Long = keyTimes[key] ?: docTime
    }

    /**
     * The keys whose array value merges row by row. Only these: a row merge is a union, so it is only safe where a
     * deletion leaves a tombstone that strips the row afterwards (expenses and goals, plus their tombstone sidecars).
     * For any other array key the union brought a deleted row back on the next sync, so those keys take whole-key
     * last-write-wins instead (item 7).
     */
    private val ROW_MERGE_KEYS: Set<String> = setOf(
        eg.rafeeq.app.expenses.ExpensesLog.EXPENSES_KEY,
        eg.rafeeq.app.expenses.ExpensesLog.EXPENSES_DELETED_KEY,
        eg.rafeeq.app.goals.GoalsStore.KEY,
        eg.rafeeq.app.goals.GoalsStore.DELETED_KEY,
    )

    private fun parse(payload: String, docTime: Long): Side? {
        val root = Json.asObject(Json.parse(payload)) ?: return null
        val rawKeys = Json.asObject(root["keys"]) ?: return null
        val keys = LinkedHashMap<String, String>()
        for ((k, v) in rawKeys) keys[k] = Json.string(v) ?: return null
        fun times(field: String): Map<String, Long> {
            val raw = Json.asObject(root[field]) ?: return emptyMap()
            val out = LinkedHashMap<String, Long>()
            for ((k, v) in raw) Json.number(v)?.let { out[k] = it.toLong() }
            return out
        }
        return Side(keys, times("keyTimes"), times("deletedKeys"), docTime)
    }

    /** True when [payload] is a key/value group this merge understands. */
    fun isMergeable(payload: String): Boolean = parse(payload, 0L) != null

    /**
     * Merges [localPayload] with [remotePayload]. [agreedAt] is the last sync
     * point both sides shared (engine: max(lastDownloadedAt, upload time));
     * a key changed on both sides after it, with different values, conflicts.
     * Returns null when either side is not a key/value payload.
     */
    fun merge(
        docId: String,
        localPayload: String,
        localDocTime: Long,
        remotePayload: String,
        remoteDocTime: Long,
        agreedAt: Long
    ): MergeResult? {
        val local = parse(localPayload, localDocTime) ?: return null
        val remote = parse(remotePayload, remoteDocTime) ?: return null

        val allKeys = LinkedHashSet<String>().apply {
            addAll(local.keys.keys); addAll(remote.keys.keys)
            addAll(local.deletedKeys.keys); addAll(remote.deletedKeys.keys)
        }
        val mergedKeys = LinkedHashMap<String, String>()
        val mergedTimes = LinkedHashMap<String, Long>()
        val mergedDeleted = LinkedHashMap<String, Long>()
        val conflicts = ArrayList<Conflict>()

        for (key in allKeys) {
            val localValue = local.keys[key]
            val remoteValue = remote.keys[key]
            val localTime = if (localValue != null) local.timeOf(key) else Long.MIN_VALUE
            val remoteTime = if (remoteValue != null) remote.timeOf(key) else Long.MIN_VALUE
            val tombstone = maxOf(
                local.deletedKeys[key] ?: Long.MIN_VALUE,
                remote.deletedKeys[key] ?: Long.MIN_VALUE
            )

            // Array-of-id-objects values merge row by row instead of whole-key, for the keys that tombstone rows.
            if (key in ROW_MERGE_KEYS && localValue != null && remoteValue != null && localValue != remoteValue) {
                val rowMerged = mergeRows(localValue, remoteValue)
                if (rowMerged != null) {
                    if (tombstone > maxOf(localTime, remoteTime)) {
                        mergedDeleted[key] = tombstone
                    } else {
                        mergedKeys[key] = rowMerged
                        mergedTimes[key] = maxOf(localTime, remoteTime)
                    }
                    continue
                }
            }

            val winnerTime = maxOf(localTime, remoteTime)
            if (tombstone != Long.MIN_VALUE && tombstone >= winnerTime) {
                mergedDeleted[key] = tombstone
                continue
            }
            if (localValue == null && remoteValue == null) continue
            val keptRemote = remoteTime > localTime
            val winner = if (keptRemote) remoteValue else localValue
            if (winner == null) continue
            mergedKeys[key] = winner
            mergedTimes[key] = winnerTime

            val bothChanged = localValue != null && remoteValue != null &&
                localValue != remoteValue &&
                localTime > agreedAt && remoteTime > agreedAt
            if (bothChanged) {
                conflicts.add(Conflict(docId, key, keptRemote, winnerTime))
            }
        }

        stripTombstonedRows(mergedKeys)

        val payload = Json.write(
            linkedMapOf<String, Any?>(
                "keys" to mergedKeys,
                "keyTimes" to mergedTimes,
                "deletedKeys" to mergedDeleted
            )
        )
        return MergeResult(
            payload = payload,
            conflicts = conflicts,
            changedLocal = !sameKeys(payload, localPayload),
            changedRemote = !sameKeys(payload, remotePayload)
        )
    }

    /** Removes rows whose id carries a deletion tombstone in the merged sidecar. */
    private fun stripTombstonedRows(mergedKeys: LinkedHashMap<String, String>) {
        stripTombstoned(mergedKeys,
            eg.rafeeq.app.expenses.ExpensesLog.EXPENSES_KEY,
            eg.rafeeq.app.expenses.ExpensesLog.EXPENSES_DELETED_KEY)
        stripTombstoned(mergedKeys,
            eg.rafeeq.app.goals.GoalsStore.KEY,
            eg.rafeeq.app.goals.GoalsStore.DELETED_KEY)
    }

    private fun stripTombstoned(mergedKeys: LinkedHashMap<String, String>, rowsKey: String, sidecarKey: String) {
        val rowsText = mergedKeys[rowsKey] ?: return
        val sidecar = mergedKeys[sidecarKey] ?: return
        val deleted = (Json.asArray(Json.parse(sidecar)) ?: return)
            .mapNotNull { Json.asObject(it)?.let { row -> Json.string(row["id"]) } }
            .toSet()
        if (deleted.isEmpty()) return
        val rows = Json.asArray(Json.parse(rowsText)) ?: return
        val kept = rows.filter { row ->
            val id = Json.asObject(row)?.let { Json.string(it["id"]) }
            id == null || id !in deleted
        }
        if (kept.size != rows.size) {
            mergedKeys[rowsKey] = Json.write(kept)
        }
    }

    /** Compares only the keys map (sidecar-only differences need no apply/upload). */
    private fun sameKeys(a: String, b: String): Boolean {
        val sa = parse(a, 0L) ?: return a == b
        val sb = parse(b, 0L) ?: return false
        return sa.keys == sb.keys
    }

    /**
     * Row merge for a JSON array of objects with string `id`. Item time is
     * `updatedAt` else `createdAt` else 0. Returns null when either value is
     * not that shape (caller falls back to whole-key merge).
     */
    internal fun mergeRows(localValue: String, remoteValue: String): String? {
        fun rows(value: String): LinkedHashMap<String, Map<String, Any?>>? {
            val raw = Json.asArray(Json.parse(value)) ?: return null
            val out = LinkedHashMap<String, Map<String, Any?>>()
            for (item in raw) {
                val obj = Json.asObject(item) ?: return null
                val id = Json.string(obj["id"]) ?: return null
                out[id] = obj
            }
            return out
        }
        val local = rows(localValue) ?: return null
        val remote = rows(remoteValue) ?: return null
        fun timeOf(row: Map<String, Any?>): Long =
            (Json.number(row["deletedAt"]) ?: Json.number(row["updatedAt"]) ?: Json.number(row["createdAt"]))?.toLong() ?: 0L
        val merged = LinkedHashMap<String, Map<String, Any?>>()
        for (id in LinkedHashSet<String>().apply { addAll(local.keys); addAll(remote.keys) }) {
            val l = local[id]
            val r = remote[id]
            merged[id] = when {
                l == null -> r!!
                r == null -> l
                timeOf(r) > timeOf(l) -> r
                else -> l
            }
        }
        return Json.write(merged.values.toList())
    }
}
