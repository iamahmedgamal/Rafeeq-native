package eg.rafeeq.app.expenses

import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.storage.Stored
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class CurrentFinancialDocumentIntegrityTest {
    private val now = Instant.parse("2026-12-25T10:00:00Z")
    private val row = """{"id":"valid","amount":27.5,"date":"2026-12-25","category":"food"}"""
    private val goal = """{"id":"g1","title":"هدف","due":"","done":false}"""
    private class Memory : ExpensesKeyValue {
        val data = mutableMapOf<String, String>()
        override fun get(key: String) = data[key]
        override fun set(key: String, value: String) { data[key] = value }
        override fun remove(key: String) { data.remove(key) }
    }

    @Test fun incompleteOrMixedCurrentLogIsBrokenAndCannotBeReplaced() {
        for (bad in listOf("[$row", "[$row] trailing", "[$row,null]", "[$row,{\"id\":\"damaged\"}]", "[$row,{\"id\":\"x\",\"amount\":5,\"date\":\"bad\"}]")) {
            val store = Memory()
            store.set(ExpensesLog.EXPENSES_KEY, bad)
            store.set(ExpensesLog.LEGACY_MIGRATED_KEY, "1")
            assertTrue(bad, ExpensesLog.loadExpensesState(store, now) is Stored.Broken)
            assertFalse(bad, ExpensesLog.saveExpenses(emptyList(), store))
            assertEquals(bad, store.get(ExpensesLog.EXPENSES_KEY))
        }
    }

    @Test fun malformedDeletionLogCannotBeRewrittenOrMasqueradeAsEmpty() {
        val good = """{"id":"valid","deletedAt":400}"""
        for (bad in listOf("", "[$good", "[$good]x", "[$good,null]", "[$good,{}]", """[{"id":"a","deletedAt":-1}]""")) {
            val store = Memory()
            store.set(ExpensesLog.EXPENSES_DELETED_KEY, bad)
            store.set(ExpensesLog.EXPENSES_KEY, "[$row]")
            val before = store.data.toMap()
            assertTrue(ExpensesLog.loadExpensesState(store, now) is Stored.Broken)
            assertFalse(ExpensesLog.saveExpenses(emptyList(), store))
            assertFalse(ExpensesLog.recordDeletion(store, "another", 1L))
            assertEquals(before, store.data)
        }
        val ok = Memory()
        ok.set(ExpensesLog.EXPENSES_DELETED_KEY, """[$good,{"id":"valid","deletedAt":200}]""")
        assertTrue(ExpensesLog.recordDeletion(ok, "other", 3L))
        assertEquals(mapOf("valid" to 400L, "other" to 3L), ExpensesLog.tombstones(ok))
    }

    @Test fun silentWriteFailuresDoNotConfirmAnExpenseOrItsDeletion() {
        val blocked = object : ExpensesKeyValue by Memory() {
            override fun set(key: String, value: String) {}
        }
        assertFalse(ExpensesLog.saveExpenses(emptyList(), blocked))
        assertFalse(ExpensesLog.recordDeletion(blocked, "id", 4L))
    }

    @Test fun migrationCannotSealDamagedCurrentOrLegacySource() {
        val legacy = """[{"id":"exp_1798192800000","amount":15,"date":"2026-12-25"}]"""
        for ((current, old) in listOf("[$row,null]" to legacy, "[$row]" to legacy.dropLast(1))) {
            val store = Memory()
            store.set(ExpensesLog.EXPENSES_KEY, current)
            store.set(ExpensesLog.LEGACY_EXPENSES_KEY, old)
            val before = store.data.toMap()
            assertEquals(0, ExpensesLog.migrateLegacyExpenses(store, now))
            assertEquals(before, store.data)
        }
    }

    @Test fun retainedScreenCannotEraseWidgetAddsSyncEditsOrDeletions() {
        val store = Memory()
        store.set(ExpensesLog.LEGACY_MIGRATED_KEY, "1")
        store.set(ExpensesLog.EXPENSES_KEY, "[$row]")
        val seen = ExpensesLog.loadExpenses(store, now)
        val original = seen.single()
        val added = original.copy(id = "widget")
        for (actual in listOf(seen + added, listOf(original.copy(amount = 5.0)), emptyList())) {
            assertTrue(ExpensesLog.saveExpenses(actual, store))
            val before = store.data.toMap()
            for (next in listOf(emptyList(), seen + original.copy(id = "new"), listOf(original.copy(note = "edit")))) {
                assertEquals(ExpensesLog.SaveResult.CHANGED, ExpensesLog.saveIfCurrent(next, store, seen))
                assertEquals(before, store.data)
            }
        }
        assertEquals(ExpensesLog.SaveResult.SAVED, ExpensesLog.saveIfCurrent(seen, store, emptyList()))
        assertEquals(seen, ExpensesLog.loadExpenses(store, now))
        ExpensesLog.recordDeletion(store, original.id, 4L)
        assertEquals(ExpensesLog.SaveResult.CHANGED, ExpensesLog.saveIfCurrent(seen + added, store, seen))
        assertEquals(ExpensesLog.SaveResult.SAVED, ExpensesLog.saveIfCurrent(listOf(added), store, emptyList()))
        assertEquals(listOf(added), ExpensesLog.loadExpenses(store, now))
    }

    @Test fun validCurrentAndLegacyRowsStillMergeAndSave() {
        val store = Memory()
        store.set(ExpensesLog.EXPENSES_KEY, "[$row]")
        store.set(ExpensesLog.LEGACY_EXPENSES_KEY, """[{"id":"exp_1798192800000","amount":15,"date":"2026-12-25"}]""")
        assertEquals(1, ExpensesLog.migrateLegacyExpenses(store, now))
        val rows = (ExpensesLog.loadExpensesState(store, now) as Stored.Ok).value
        assertEquals(2, rows.size)
        assertTrue(ExpensesLog.saveExpenses(rows, store))
        assertEquals(rows, (ExpensesLog.loadExpensesState(store, now) as Stored.Ok).value)
    }

    @Test fun goalsWithMissingIdsOrTruncatedDocumentsAreNotEmptyOrPartial() {
        for (bad in listOf("[$goal", "[$goal]x", "[$goal,null]", "[$goal,{\"title\":\"lost\"}]", "[$goal,{\"id\":\"\"}]")) {
            assertTrue(bad, GoalsStore.readState(bad) is Stored.Broken)
        }
        val ok = GoalsStore.readState("[$goal]") as Stored.Ok
        assertEquals("هدف", ok.value.single().title)
        assertEquals(ok, GoalsStore.readState(GoalsStore.write(ok.value)))
    }

    @Test fun completeReaderRejectsMalformedWhileLegacyReaderRemainsCompatible() {
        for (bad in listOf("[1", "[1] junk", "[1,]", "[truex]", "{\"x\" 1}", "{\"x\":1,}", "{\"x\":1,\"x\":2}", "\"bad\\q\"")) {
            assertTrue(bad, runCatching { Json.parseComplete(bad) }.isFailure)
        }
        assertEquals(listOf(1.0), Json.parse("[1"))
        assertEquals(listOf(1.0), Json.parseComplete(" [1] "))
        assertEquals(mapOf("a" to listOf(true, null, -2.5e3)), Json.parseComplete("""{"a":[true,null,-2.5e3]}"""))
    }
}
