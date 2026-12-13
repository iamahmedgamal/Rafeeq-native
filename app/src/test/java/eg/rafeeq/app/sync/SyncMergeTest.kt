package eg.rafeeq.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {

    private fun payload(keys: Map<String, String>, times: Map<String, Long> = emptyMap(),
                        deleted: Map<String, Long> = emptyMap()): String {
        val sb = StringBuilder("{\"keys\":{")
        sb.append(keys.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" })
        sb.append("}")
        if (times.isNotEmpty()) {
            sb.append(",\"keyTimes\":{")
            sb.append(times.entries.joinToString(",") { "\"${it.key}\":${it.value}" })
            sb.append("}")
        }
        if (deleted.isNotEmpty()) {
            sb.append(",\"deletedKeys\":{")
            sb.append(deleted.entries.joinToString(",") { "\"${it.key}\":${it.value}" })
            sb.append("}")
        }
        sb.append("}")
        return sb.toString()
    }

    @Test
    fun differentKeysOnTwoDevicesBothSurvive() {
        val local = payload(mapOf("a" to "1"), mapOf("a" to 200L))
        val remote = payload(mapOf("b" to "2"), mapOf("b" to 300L))
        val merged = SyncMerge.merge("expenses", local, 200L, remote, 300L, agreedAt = 100L)!!
        assertTrue(merged.payload.contains("\"a\":\"1\""))
        assertTrue(merged.payload.contains("\"b\":\"2\""))
        assertTrue(merged.changedLocal)
        assertTrue(merged.changedRemote)
        assertTrue(merged.conflicts.isEmpty())
    }

    @Test
    fun sameKeyBothChangedReportsConflictAndKeepsNewer() {
        val local = payload(mapOf("a" to "local"), mapOf("a" to 200L))
        val remote = payload(mapOf("a" to "remote"), mapOf("a" to 300L))
        val merged = SyncMerge.merge("expenses", local, 200L, remote, 300L, agreedAt = 100L)!!
        assertTrue(merged.payload.contains("\"a\":\"remote\""))
        assertEquals(1, merged.conflicts.size)
        assertTrue(merged.conflicts[0].keptRemote)
    }

    @Test
    fun tombstoneDeletesAndDoesNotResurrect() {
        val local = payload(emptyMap(), deleted = mapOf("a" to 400L))
        val remote = payload(mapOf("a" to "old"), mapOf("a" to 300L))
        val merged = SyncMerge.merge("family", local, 400L, remote, 300L, agreedAt = 100L)!!
        assertFalse(merged.payload.contains("\"a\":\"old\""))
        assertTrue(merged.payload.contains("\"deletedKeys\""))
    }

    @Test
    fun rowsMergeById() {
        val localRows = "[{\"id\":\"1\",\"amount\":10,\"createdAt\":100},{\"id\":\"2\",\"amount\":20,\"createdAt\":200}]"
        val remoteRows = "[{\"id\":\"1\",\"amount\":10,\"createdAt\":100},{\"id\":\"3\",\"amount\":30,\"createdAt\":300}]"
        val merged = SyncMerge.mergeRows(localRows, remoteRows)!!
        assertTrue(merged.contains("\"id\":\"2\""))
        assertTrue(merged.contains("\"id\":\"3\""))
    }

    @Test
    fun oversizeMessageIsNotSilent() {
        val status = SyncStatus(tooLargeDocs = listOf(SyncDocs.VAULT))
        assertTrue(status.needsAttention)
        assertTrue(status.message!!.contains("خزنتك"))
    }

    @Test
    fun pinWarningShowsOnceBeforeFirstPin() {
        val store = object : eg.rafeeq.app.storage.KeyValueStore {
            val map = HashMap<String, String>()
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String) { map[key] = value }
            override fun remove(key: String) { map.remove(key) }
            override fun keys(): Set<String> = map.keys
        }
        assertTrue(VaultPinWarning.shouldShow(store, vaultAlreadyHasPin = false))
        VaultPinWarning.acknowledge(store)
        assertFalse(VaultPinWarning.shouldShow(store, vaultAlreadyHasPin = false))
        assertFalse(VaultPinWarning.shouldShow(store, vaultAlreadyHasPin = true))
    }
}
