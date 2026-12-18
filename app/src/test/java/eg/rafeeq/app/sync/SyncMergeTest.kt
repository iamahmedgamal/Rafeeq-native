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
    fun deletedExpenseRowDoesNotResurrectFromOtherDevice() {
        // Device A deleted row 1 (tombstone sidecar synced, row gone locally);
        // device B still holds rows 1 and 2. Merged must keep 2, drop 1, keep tombstone.
        val esc = { v: String -> v.replace("\"", "\\\"") }
        val local = payload(mapOf(
            "rfq_expenses_v1" to esc("[{\"id\":\"2\",\"amount\":20,\"createdAt\":200}]"),
            "rfq_expenses_deleted_v1" to esc("[{\"id\":\"1\",\"deletedAt\":400}]")
        ), mapOf("rfq_expenses_v1" to 400L, "rfq_expenses_deleted_v1" to 400L))
        val remote = payload(mapOf(
            "rfq_expenses_v1" to esc("[{\"id\":\"1\",\"amount\":10,\"createdAt\":100},{\"id\":\"2\",\"amount\":20,\"createdAt\":200}]")
        ), mapOf("rfq_expenses_v1" to 300L))
        val merged = SyncMerge.merge("expenses", local, 400L, remote, 300L, agreedAt = 100L)!!
        assertFalse(merged.payload.contains("\\\"id\\\":\\\"1\\\",\\\"amount\\\""))
        assertTrue(merged.payload.contains("\\\"id\\\":\\\"2\\\""))
        assertTrue(merged.payload.contains("rfq_expenses_deleted_v1"))
        assertTrue(merged.changedRemote)
    }

    @Test
    fun expenseTombstoneRecordedAndFiltersLoadAndSave() {
        val map = HashMap<String, String>()
        val store = object : eg.rafeeq.app.expenses.ExpensesKeyValue {
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String) { map[key] = value }
            override fun remove(key: String) { map.remove(key) }
        }
        val row = eg.rafeeq.app.expenses.ExpensesLog.Expense(
            id = "ex_1", amount = 10.0, category = "food", note = "", date = "2026-12-16", createdAt = 100L
        )
        eg.rafeeq.app.expenses.ExpensesLog.saveExpenses(listOf(row), store)
        val next = eg.rafeeq.app.expenses.ExpensesLog.deleteExpense(listOf(row), "ex_1", store, 400L)
        assertTrue(next.isEmpty())
        assertEquals(400L, eg.rafeeq.app.expenses.ExpensesLog.tombstones(store)["ex_1"])
        // A stale copy arriving later (sync apply / old list) neither loads nor re-saves.
        eg.rafeeq.app.expenses.ExpensesLog.saveExpenses(listOf(row), store)
        assertFalse(map["rfq_expenses_v1"]!!.contains("ex_1"))
        map["rfq_expenses_v1"] = "[{\"id\":\"ex_1\",\"amount\":10,\"category\":\"food\",\"note\":\"\",\"date\":\"2026-12-16\",\"createdAt\":100}]"
        val loaded = eg.rafeeq.app.expenses.ExpensesLog.loadExpenses(store, java.time.Instant.ofEpochMilli(500L))
        assertTrue(loaded.isEmpty())
    }

    @Test
    fun deletedGoalRowDoesNotResurrectFromOtherDevice() {
        // Device A deleted goal_1 (tombstone sidecar synced, row gone locally);
        // device B still holds goal_1 and goal_2. Merged must keep goal_2 only.
        val esc = { v: String -> v.replace("\"", "\\\"") }
        val local = payload(mapOf(
            "rafeeq_life_goals_v1" to esc("[{\"id\":\"goal_2\",\"title\":\"ب\",\"createdAt\":200}]"),
            "rfq_goals_deleted_v1" to esc("[{\"id\":\"goal_1\",\"deletedAt\":400}]")
        ), mapOf("rafeeq_life_goals_v1" to 400L, "rfq_goals_deleted_v1" to 400L))
        val remote = payload(mapOf(
            "rafeeq_life_goals_v1" to esc("[{\"id\":\"goal_1\",\"title\":\"أ\",\"createdAt\":100},{\"id\":\"goal_2\",\"title\":\"ب\",\"createdAt\":200}]")
        ), mapOf("rafeeq_life_goals_v1" to 300L))
        val merged = SyncMerge.merge("goals", local, 400L, remote, 300L, agreedAt = 100L)!!
        assertFalse(merged.payload.contains("goal_1\\\",\\\"title"))
        assertTrue(merged.payload.contains("goal_2"))
        assertTrue(merged.payload.contains("rfq_goals_deleted_v1"))
        assertTrue(merged.changedRemote)
    }

    @Test
    fun goalTombstoneRecordedAndFiltersReadAndWrite() {
        val goal = eg.rafeeq.app.goals.GoalsStore.Goal(
            id = "goal_1", title = "هدف", category = "شخصي", due = "",
            done = false, createdAt = 100L, completedAt = null
        )
        val (next, sidecar) = eg.rafeeq.app.goals.GoalsStore.delete(listOf(goal), "goal_1", null, 400L)
        assertTrue(next.isEmpty())
        assertEquals(400L, eg.rafeeq.app.goals.GoalsStore.tombstones(sidecar)["goal_1"])
        assertEquals("[{\"id\":\"goal_1\",\"deletedAt\":400}]", sidecar)
        // A stale copy arriving later neither reads nor re-writes.
        val stale = eg.rafeeq.app.goals.GoalsStore.write(listOf(goal))
        assertTrue(eg.rafeeq.app.goals.GoalsStore.read(stale, sidecar).isEmpty())
        assertFalse(eg.rafeeq.app.goals.GoalsStore.write(listOf(goal), sidecar).contains("goal_1"))
        // Newest stamp wins; corrupt sidecar means no tombstones, never a crash.
        val older = eg.rafeeq.app.goals.GoalsStore.recordDeletion(sidecar, "goal_1", 100L)
        assertEquals(400L, eg.rafeeq.app.goals.GoalsStore.tombstones(older)["goal_1"])
        assertTrue(eg.rafeeq.app.goals.GoalsStore.tombstones("{bad").isEmpty())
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
